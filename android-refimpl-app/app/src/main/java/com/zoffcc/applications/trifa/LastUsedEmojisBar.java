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
import android.database.DataSetObserver;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.vanniktech.emoji.emoji.Emoji;

import java.util.ArrayList;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.viewpager.widget.ViewPager;

/**
 * The line above the last used emojis in an emoji picker. "Edit" shows an X on every emoji, then a
 * tap removes it from the list.
 * <p>
 * The emoji library has no function to add something to its picker. But it accepts a PageTransformer,
 * and that gets the view of each tab. Every picker needs its own object of this class.
 */
final class LastUsedEmojisBar implements ViewPager.PageTransformer
{
    private static final String TAG = "trifa.LastUsedEmojisBar";

    private static final String LAST_USED_TAB_CLASS = "RecentEmojiGridView";
    private static final int BAR_HEIGHT_DP = 36;
    private static final int ICON_SIZE_DP = 18;
    private static final int NO_ICON = 0;
    // the line is in front of the emojis, or else they would get the taps
    private static final float IN_FRONT = 1.0f;

    private enum Mode
    {
        SHOW, REMOVE_ONE, ASK_REMOVE_ALL
    }

    private Mode mode = Mode.SHOW;
    private View bar = null;
    // the tab with the last used emojis. the library makes a new one when you come back from a far away tab
    private GridView grid = null;
    private ArrayAdapter<Emoji> library_adapter = null;

    /** HINT: this is called very often while you swipe between the tabs. */
    @Override
    public void transformPage(@NonNull final View page, final float position)
    {
        try
        {
            if (page == grid)
            {
                follow_the_tab();
            }
            else if (is_tab_of_last_used(page))
            {
                grid = (GridView) page;
                // HINT: views must not be added while the picker is calculating its layout
                page.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        set_up((GridView) page);
                    }
                });
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "transformPage:EE:" + e.getMessage());
        }
    }

    /**
     * It is the first tab. A tab without a width has no position yet.
     * HINT: the class of this tab can not be used from outside of the emoji library, so its name is compared
     */
    private static boolean is_tab_of_last_used(final View page)
    {
        return (page instanceof GridView) && (page.getWidth() > 0) && (page.getLeft() == 0) &&
               (LAST_USED_TAB_CLASS.equals(page.getClass().getSimpleName()));
    }

    private void set_up(final GridView new_grid)
    {
        try
        {
            if ((new_grid != grid) || (new_grid.getParent() == null))
            {
                return;
            }
            if (bar == null)
            {
                add_bar((ViewPager) new_grid.getParent());
            }

            new_grid.setPadding(new_grid.getPaddingLeft(), ChatUI.dp(new_grid.getContext(), BAR_HEIGHT_DP),
                                new_grid.getPaddingRight(), new_grid.getPaddingBottom());
            new_grid.setClipToPadding(true);

            library_adapter = adapter_of(new_grid);
            // HINT: or else the first emojis stay where they are, behind the line
            new_grid.setAdapter(library_adapter);
            library_adapter.registerDataSetObserver(new DataSetObserver()
            {
                @Override
                public void onChanged()
                {
                    hide_bar_without_emojis();
                }
            });
            new_grid.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener()
            {
                @Override
                public void onViewAttachedToWindow(View v)
                {
                    // the picker was opened again, the list could be different now
                    set_mode(Mode.SHOW);
                }

                @Override
                public void onViewDetachedFromWindow(View v)
                {
                    if (v == grid)
                    {
                        bar.setVisibility(View.GONE);
                    }
                }
            });
            set_mode(Mode.SHOW);
            follow_the_tab();
        }
        catch (Exception e)
        {
            Log.i(TAG, "set_up:EE:" + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private static ArrayAdapter<Emoji> adapter_of(final GridView grid)
    {
        return (ArrayAdapter<Emoji>) grid.getAdapter();
    }

    /** Puts the line on top of the tab, it takes no space from the other tabs. */
    private void add_bar(final ViewPager tabs)
    {
        final ViewGroup picker = (ViewGroup) tabs.getParent();
        final int height = ChatUI.dp(tabs.getContext(), BAR_HEIGHT_DP);
        final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                                               height);
        params.bottomMargin = -height;

        bar = LayoutInflater.from(tabs.getContext()).inflate(R.layout.emoji_last_used_bar, picker, false);
        bar.setTranslationZ(IN_FRONT);
        picker.addView(bar, picker.indexOfChild(tabs), params);
    }

    /** Moves the line together with the tab. */
    private void follow_the_tab()
    {
        if ((bar == null) || (grid.getParent() == null))
        {
            return;
        }
        final int left = grid.getLeft() - ((View) grid.getParent()).getScrollX();
        bar.setTranslationX(left);

        final boolean other_tab_is_open = (Math.abs(left) >= grid.getWidth());
        if ((other_tab_is_open) && (mode != Mode.SHOW))
        {
            mode = Mode.SHOW;
            grid.post(new Runnable()
            {
                @Override
                public void run()
                {
                    set_mode(Mode.SHOW);
                }
            });
        }
    }

    private void hide_bar_without_emojis()
    {
        bar.setVisibility(library_adapter.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private LastUsedEmojis last_used()
    {
        return LastUsedEmojis.get(grid.getContext());
    }

    private void set_mode(final Mode new_mode)
    {
        try
        {
            mode = new_mode;
            show_emojis();
            if (mode == Mode.SHOW)
            {
                set_text(R.string.emoji_last_used);
                hide_button(R.id.emoji_bar_left_button);
                set_button(R.id.emoji_bar_right_button, R.string.chat_sheet_edit, R.drawable.chat_ic_edit,
                           R.color.chat_accent_text, Mode.REMOVE_ONE);
            }
            else if (mode == Mode.REMOVE_ONE)
            {
                set_text(R.string.emoji_tap_to_remove);
                set_button(R.id.emoji_bar_left_button, R.string.emoji_remove_all, NO_ICON,
                           R.color.chat_ft_cancel, Mode.ASK_REMOVE_ALL);
                set_button(R.id.emoji_bar_right_button, R.string.maint_done, R.drawable.chat_ic_check,
                           R.color.chat_accent_text, Mode.SHOW);
            }
            else
            {
                // HINT: "Cancel" is where "Remove all" was, so a double tap does not remove everything
                set_text(R.string.emoji_remove_all_ask);
                set_button(R.id.emoji_bar_left_button, R.string.cancel, NO_ICON, R.color.chat_accent_text,
                           Mode.REMOVE_ONE);
                set_button(R.id.emoji_bar_right_button, R.string.info_remove, NO_ICON, R.color.chat_ft_cancel,
                           Mode.SHOW);
                remove_all_on_click(bar.findViewById(R.id.emoji_bar_right_button));
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "set_mode:EE:" + e.getMessage());
        }
    }

    /** Shows the normal emojis of the library, or our own ones with an X. */
    private void show_emojis()
    {
        library_adapter.clear();
        library_adapter.addAll(last_used().getRecentEmojis());
        hide_bar_without_emojis();

        final boolean with_x = (mode != Mode.SHOW);
        final boolean has_x = (grid.getAdapter() != library_adapter);
        if (with_x != has_x)
        {
            final int first_visible = grid.getFirstVisiblePosition();
            grid.setAdapter(with_x ? new RemoveAdapter(grid.getContext()) : library_adapter);
            grid.setSelection(first_visible);
        }
    }

    private void set_text(final int text)
    {
        ((TextView) bar.findViewById(R.id.emoji_bar_text)).setText(text);
    }

    private void hide_button(final int id)
    {
        bar.findViewById(id).setVisibility(View.GONE);
    }

    private void set_button(final int id, final int text, final int icon, final int color,
                            final Mode mode_on_click)
    {
        final TextView button = bar.findViewById(id);
        button.setVisibility(View.VISIBLE);
        button.setText(text);
        button.setTextColor(ContextCompat.getColor(button.getContext(), color));
        set_icon(button, icon);
        button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                set_mode(mode_on_click);
            }
        });
    }

    private static void set_icon(final TextView button, final int icon)
    {
        Drawable picture = null;
        if (icon != NO_ICON)
        {
            final int size = ChatUI.dp(button.getContext(), ICON_SIZE_DP);
            picture = ContextCompat.getDrawable(button.getContext(), icon).mutate();
            picture.setTint(button.getCurrentTextColor());
            picture.setBounds(0, 0, size, size);
        }
        button.setCompoundDrawablesRelative(picture, null, null, null);
    }

    private void remove_all_on_click(final View button)
    {
        button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                last_used().remove_all();
                set_mode(Mode.SHOW);
            }
        });
    }

    /** The last used emojis with an X. */
    private final class RemoveAdapter extends ArrayAdapter<Emoji>
    {
        RemoveAdapter(final Context context)
        {
            super(context, R.layout.emoji_last_used_item, new ArrayList<>(last_used().getRecentEmojis()));
        }

        @NonNull
        @Override
        public View getView(final int position, final View old_view, @NonNull final ViewGroup parent)
        {
            View item = old_view;
            if (item == null)
            {
                item = LayoutInflater.from(getContext()).inflate(R.layout.emoji_last_used_item, parent, false);
                item.getLayoutParams().height = ((GridView) parent).getColumnWidth();
            }

            final Emoji emoji = getItem(position);
            final ImageView picture = item.findViewById(R.id.emoji_item_picture);
            picture.setImageDrawable(emoji.getDrawable(getContext()));
            item.setContentDescription(getContext().getString(R.string.info_remove) + " " + emoji.getUnicode());
            item.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    remove_one(emoji);
                }
            });
            return item;
        }

        private void remove_one(final Emoji emoji)
        {
            try
            {
                last_used().remove(emoji);
                remove(emoji);
                if (isEmpty())
                {
                    set_mode(Mode.SHOW);
                }
            }
            catch (Exception e)
            {
                Log.i(TAG, "remove_one:EE:" + e.getMessage());
            }
        }
    }
}
