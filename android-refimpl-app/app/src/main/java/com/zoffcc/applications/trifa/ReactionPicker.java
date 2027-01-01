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
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.vanniktech.emoji.EmojiImageView;
import com.vanniktech.emoji.EmojiPopup;
import com.vanniktech.emoji.EmojiVariantPopup;
import com.vanniktech.emoji.EmojiView;
import com.vanniktech.emoji.RecentEmoji;
import com.vanniktech.emoji.RecentEmojiManager;
import com.vanniktech.emoji.emoji.Emoji;
import com.vanniktech.emoji.listeners.OnEmojiClickListener;
import com.vanniktech.emoji.listeners.OnEmojiLongClickListener;

import androidx.core.content.ContextCompat;

/**
 * A sheet with all emojis, to react to a message. These are the same emojis as in the message
 * input, also the last used ones. A long press shows the skin colors.
 */
final class ReactionPicker
{
    private static final String TAG = "trifa.ReactionPicker";

    private static final int EMOJIS_HEIGHT_DP = 320;
    // on a low screen (for example when the phone is rotated) it is not higher than this part of it
    private static final float EMOJIS_PART_OF_SCREEN = 0.6f;

    private ReactionPicker()
    {
    }

    static void show(final Context context, final long message_db_id)
    {
        try
        {
            final BottomSheetDialog dialog = new BottomSheetDialog(context);
            final LinearLayout content = (LinearLayout) LayoutInflater.from(context).inflate(
                    R.layout.chat_reaction_picker, null);
            add_emojis(context, dialog, content, message_db_id);

            dialog.setContentView(content);
            // HINT: or else it would close when you scroll the emojis
            dialog.getBehavior().setDraggable(false);
            dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
            dialog.show();
            ChatMessageSheet.make_sheet_background_transparent(content);
        }
        catch (Exception e)
        {
            Log.i(TAG, "show:EE:" + e.getMessage());
        }
    }

    private static void add_emojis(final Context context, final BottomSheetDialog dialog, final LinearLayout content,
                                   final long message_db_id)
    {
        final RecentEmoji recent_emojis = new RecentEmojiManager(context);
        final OnEmojiClickListener on_click = new OnEmojiClickListener()
        {
            @Override
            public void onEmojiClick(final EmojiImageView view, final Emoji emoji)
            {
                dialog.dismiss();
                recent_emojis.addEmoji(emoji);
                recent_emojis.persist();
                HelperMessageReaction.react_to_message(message_db_id, emoji.getUnicode());
            }
        };

        final EmojiVariantPopup skin_colors = new EmojiVariantPopup(content, on_click);
        final OnEmojiLongClickListener on_long_click = new OnEmojiLongClickListener()
        {
            @Override
            public void onEmojiLongClick(final EmojiImageView view, final Emoji emoji)
            {
                skin_colors.show(view, emoji);
            }
        };

        final EmojiPopup.Builder style = ChatUI.emojiPickerBuilder(content);
        style.setBackgroundColor(ContextCompat.getColor(context, R.color.chat_surface));
        style.setRecentEmoji(recent_emojis);
        final View emojis = new EmojiView(context, on_click, on_long_click, style);
        hide_delete_key(emojis);
        content.addView(emojis, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height(context)));
    }

    /** The last tab deletes an emoji from the message input. There is nothing to delete here. */
    private static void hide_delete_key(final View emojis)
    {
        final ViewGroup tabs = emojis.findViewById(com.vanniktech.emoji.R.id.emojiViewTab);
        if ((tabs != null) && (tabs.getChildCount() > 0))
        {
            tabs.getChildAt(tabs.getChildCount() - 1).setVisibility(View.GONE);
        }
    }

    private static int height(final Context context)
    {
        final int screen_height_dp = context.getResources().getConfiguration().screenHeightDp;
        final int height_dp = Math.min(EMOJIS_HEIGHT_DP, (int) (screen_height_dp * EMOJIS_PART_OF_SCREEN));
        return ChatUI.dp(context, height_dp);
    }
}
