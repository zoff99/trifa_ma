package com.zoffcc.applications.trifa;

import android.content.Context;
import android.view.View;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

/**
 * Shared scroll code of the three message lists (friend, group, conference):
 * shows or hides the round "jump to the newest message" button.
 */
final class ChatScrollHelper
{
    private ChatScrollHelper()
    {
        // only static helpers
    }

    /**
     * Call this when the message list was scrolled.
     * At the bottom of the list the button fades out, anywhere else it fades in.
     * The button is only touched when the state changes.
     *
     * @param was_at_bottom the state before this scroll
     * @return the new state: true if the list is at the bottom now
     */
    static boolean update_jump_to_bottom_button(final LinearLayoutManager layout_manager, final boolean was_at_bottom,
                                                final FloatingActionButton button, final Context context,
                                                final String caller_class_name)
    {
        try
        {
            final int visible_item_count = layout_manager.getChildCount();
            final int total_item_count = layout_manager.getItemCount();
            final int first_visible_item = layout_manager.findFirstVisibleItemPosition();
            final boolean at_bottom = (first_visible_item + visible_item_count >= total_item_count);

            if (at_bottom == was_at_bottom)
            {
                // nothing changed
                return was_at_bottom;
            }

            try
            {
                if (at_bottom)
                {
                    HelperGeneric.do_fade_anim_on_fab(button, false, caller_class_name);
                    button.setSupportBackgroundTintList(
                            ContextCompat.getColorStateList(context, R.color.message_list_scroll_to_bottom_fab_bg_normal));
                }
                else
                {
                    HelperGeneric.do_fade_anim_on_fab(button, true, caller_class_name);
                    button.setVisibility(View.VISIBLE);
                }
            }
            catch (Exception ignored)
            {
                // the button may be gone already; the state is still correct
            }
            return at_bottom;
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return was_at_bottom;
        }
    }
}
