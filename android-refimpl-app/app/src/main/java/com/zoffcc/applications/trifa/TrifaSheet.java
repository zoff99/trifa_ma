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
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import androidx.appcompat.widget.SwitchCompat;
import androidx.core.view.ViewCompat;

/**
 * A small builder for the bottom sheets of the app. Every sheet made with it
 * looks exactly like the message sheet (ChatMessageSheet): grab handle, a
 * preview card with a title and a second line, and rows below it.
 * <p>
 * Example:
 * <pre>
 *     final TrifaSheet sheet = TrifaSheet.create(context, "Anna", "online");
 *     sheet.action(R.drawable.chat_ic_info, R.string.layout___info, run_info);
 *     sheet.danger(R.drawable.chat_ic_delete, R.string.layout___delete, run_delete);
 *     sheet.show();
 * </pre>
 * Every action row closes the sheet first, then runs its action.
 * Nothing here throws: errors are only printed.
 */
final class TrifaSheet
{
    // the long text of text_block(): font size and side space
    private static final float TEXT_BLOCK_SIZE_SP = 12f;
    private static final float TEXT_BLOCK_SIDE_DP = 22f;

    private final Context context;
    private final BottomSheetDialog dialog;
    private final View content;
    private final LinearLayout rows;

    /** Called when a switch row is tapped, with the new state. */
    interface OnToggle
    {
        void changed(boolean on);
    }

    private TrifaSheet(Context context)
    {
        this.context = context;
        this.dialog = new BottomSheetDialog(context);
        this.content = LayoutInflater.from(context).inflate(R.layout.chat_message_sheet, null);
        this.rows = content.findViewById(R.id.chat_sheet_rows);
    }

    /**
     * A new sheet. title: the first line of the preview card (null: no preview
     * card). meta: the small second line (null: no second line).
     */
    static TrifaSheet create(Context context, String title, CharSequence meta)
    {
        final TrifaSheet sheet = new TrifaSheet(context);
        try
        {
            final View preview = sheet.content.findViewById(R.id.chat_sheet_preview);
            final TextView title_view = sheet.content.findViewById(R.id.chat_sheet_preview_title);
            final TextView meta_view = sheet.content.findViewById(R.id.chat_sheet_preview_meta);
            if (title == null)
            {
                preview.setVisibility(View.GONE);
            }
            else
            {
                title_view.setText(title);
            }
            if (meta == null)
            {
                meta_view.setVisibility(View.GONE);
            }
            else
            {
                meta_view.setText(meta);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return sheet;
    }

    /** Shows the whole title, never cut, and lets the user select and copy it (for links and ids). */
    TrifaSheet full_title()
    {
        try
        {
            final TextView title_view = content.findViewById(R.id.chat_sheet_preview_title);
            title_view.setMaxLines(Integer.MAX_VALUE);
            title_view.setEllipsize(null);
            title_view.setTextIsSelectable(true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /**
     * Makes the title larger and puts it into a box that scrolls when the
     * title is longer than max_lines lines. So a very long title (a link)
     * can never push the second line and the action rows off the screen.
     * Call full_title() first, so the whole title is in the box.
     */
    TrifaSheet scrolling_title(float text_sp, int max_lines)
    {
        try
        {
            final TextView title_view = content.findViewById(R.id.chat_sheet_preview_title);
            // the text size first: the box height comes from the line height
            title_view.setTextSize(TypedValue.COMPLEX_UNIT_SP, text_sp);

            final ViewGroup parent = (ViewGroup) title_view.getParent();
            final int index = parent.indexOfChild(title_view);
            final MaxHeightScrollView box = (MaxHeightScrollView) LayoutInflater.from(context).inflate(
                    R.layout.chat_sheet_title_box, parent, false);
            box.setMaxHeight(title_view.getLineHeight() * max_lines);
            // Same fix as in GroupPrivatePeerPicker: a scroll gesture inside the
            // box must scroll the link and never move the whole bottom sheet.
            // 1) no nested scrolling, else the box hands its scroll to the sheet
            ViewCompat.setNestedScrollingEnabled(box, false);
            // 2) a touch on the box: the views above it must keep their hands off
            box.setOnTouchListener(new View.OnTouchListener()
            {
                @Override
                public boolean onTouch(View v, MotionEvent event)
                {
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    // false: the box still scrolls normally
                    return false;
                }
            });
            // 3) the selectable link text takes the touch first, so the box
            //    never sees it: block only ABOVE the box, so the box itself
            //    can still take the move and scroll
            title_view.setOnTouchListener(new View.OnTouchListener()
            {
                @Override
                public boolean onTouch(View v, MotionEvent event)
                {
                    box.getParent().requestDisallowInterceptTouchEvent(true);
                    // false: selecting the text still works
                    return false;
                }
            });

            parent.removeViewAt(index);
            box.addView(title_view, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                               ViewGroup.LayoutParams.WRAP_CONTENT));
            parent.addView(box, index);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /** Text size of the second line of the preview card, and the space above it. */
    TrifaSheet meta_style(float text_sp, float space_above_dp)
    {
        try
        {
            final TextView meta_view = content.findViewById(R.id.chat_sheet_preview_meta);
            meta_view.setTextSize(TypedValue.COMPLEX_UNIT_SP, text_sp);
            final ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) meta_view.getLayoutParams();
            params.topMargin = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, space_above_dp,
                                                                    context.getResources().getDisplayMetrics()));
            meta_view.setLayoutParams(params);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /** A normal action row. */
    TrifaSheet action(int icon, int label, Runnable action)
    {
        try
        {
            ChatMessageSheet.add_action(context, dialog, rows, icon, label, false, action);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /** A normal action row with a label text that is already made. */
    TrifaSheet action(int icon, String label, Runnable action)
    {
        try
        {
            ChatMessageSheet.add_action(context, dialog, rows, icon, label, false, action);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /** A red action row (delete, leave, ...). The action itself still asks before it deletes. */
    TrifaSheet danger(int icon, int label, Runnable action)
    {
        try
        {
            ChatMessageSheet.add_action(context, dialog, rows, icon, label, true, action);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /** A red action row with a label text that is already made. */
    TrifaSheet danger(int icon, String label, Runnable action)
    {
        try
        {
            ChatMessageSheet.add_action(context, dialog, rows, icon, label, true, action);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /** A "label ... value" row. */
    TrifaSheet info(int label, String value)
    {
        try
        {
            ChatMessageSheet.add_info_row(context, rows, label, value);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /** A "label ... value" row with a label text that is already made. */
    TrifaSheet info(String label, String value)
    {
        try
        {
            ChatMessageSheet.add_info_row(context, rows, label, value);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /**
     * A row with a switch at the end. A tap on the row flips the switch at once
     * and calls on_toggle with the new state. The sheet stays open.
     */
    TrifaSheet toggle(int icon, int label, boolean on, final OnToggle on_toggle)
    {
        try
        {
            final View row = LayoutInflater.from(context).inflate(R.layout.chat_sheet_switch_row, rows, false);
            final ImageView icon_view = row.findViewById(R.id.chat_sheet_switch_icon);
            icon_view.setImageResource(icon);
            icon_view.setImageTintList(ColorStateList.valueOf(ChatUI.color(context, R.color.chat_accent_text)));
            ((TextView) row.findViewById(R.id.chat_sheet_switch_text)).setText(label);
            final SwitchCompat switch_view = row.findViewById(R.id.chat_sheet_switch);
            switch_view.setChecked(on);
            row.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    try
                    {
                        final boolean new_state = !switch_view.isChecked();
                        switch_view.setChecked(new_state);
                        on_toggle.changed(new_state);
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
            });
            rows.addView(row);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /**
     * A long text (for example all database fields of a message) in a small
     * monospace font. It can be selected and copied, and it scrolls inside
     * the sheet when it is long.
     */
    TrifaSheet text_block(String text)
    {
        try
        {
            final float density = context.getResources().getDisplayMetrics().density;
            final TextView text_view = new TextView(context);
            text_view.setText(text);
            text_view.setTextIsSelectable(true);
            text_view.setTypeface(android.graphics.Typeface.MONOSPACE);
            text_view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, TEXT_BLOCK_SIZE_SP);
            text_view.setTextColor(ChatUI.color(context, R.color.chat_text));
            final int side = Math.round(TEXT_BLOCK_SIDE_DP * density);
            text_view.setPadding(side, 0, side, 0);
            final androidx.core.widget.NestedScrollView scroll = new androidx.core.widget.NestedScrollView(context);
            scroll.addView(text_view);
            rows.addView(scroll);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /** Adds any other view below the rows (for example a list or an input field). */
    TrifaSheet view(View extra)
    {
        try
        {
            rows.addView(extra);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /**
     * Opens the sheet fully at once (not half), for sheets with an input
     * field: the keyboard then pushes the whole sheet up.
     */
    TrifaSheet expanded()
    {
        try
        {
            dialog.getBehavior().setSkipCollapsed(true);
            dialog.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
            if (dialog.getWindow() != null)
            {
                dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return this;
    }

    /** The dialog, for the rare case that a caller must close it itself. */
    BottomSheetDialog dialog()
    {
        return dialog;
    }

    /** Shows the sheet. */
    void show()
    {
        try
        {
            dialog.setContentView(content);
            dialog.show();
            ChatMessageSheet.make_sheet_background_transparent(content);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
