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

/**
 * All text and emoji sizes that follow the setting "Font size", in one place.
 * <p>
 * Every size is a table with one value per step of the setting (step 0 .. 6,
 * the default is step 2, see MainActivity.PREF_GLOBAL_FONT_SIZE_DEFAULT).
 * To make a text bigger or smaller, change its table here. Nothing else.
 * <p>
 * Read a size with get(TABLE). It never throws: a step outside the table
 * uses the nearest end of the table.
 * <p>
 * Sizes that are not text (for example avatar heights) are in ScaledSizes.
 */
final class TextSizes
{
    // ------------------------------------------------------------------
    // chat message bubbles (friend, conference and group chats)
    // ------------------------------------------------------------------

    /** message text in a bubble, in sp */
    static final int[] MESSAGE_TEXT_SP = {9, 11, 15, 20, 25, 30, 45};

    /** emoji inside a message text, in dp */
    static final int[] MESSAGE_EMOJI_DP = {13, 18, 25, 36, 40, 40, 40};

    /** emoji of a message that has only emoji (they are shown bigger), in dp */
    static final int[] MESSAGE_EMOJI_ONLY_DP = {26, 36, 50, 72, 80, 80, 80};

    /** system messages in the group chat (smaller than a message, at least 9), in sp */
    static final int[] SYSTEM_MESSAGE_TEXT_SP = {9, 9, 10, 15, 20, 25, 40};

    /** file name on a file card in the chat, in sp (grows slower, so a name still fits) */
    static final int[] FILE_NAME_SP = {12, 13, 15, 17, 19, 21, 23};

    /** the "TYPE - size" line under a file name, in sp */
    static final int[] FILE_META_SP = {10, 10, 12, 14, 16, 18, 20};

    // ------------------------------------------------------------------
    // message input at the bottom of the chats
    // ------------------------------------------------------------------

    /** text in the message input, in sp (never below 16 to stay readable, never above 30) */
    static final int[] INPUT_TEXT_SP = {16, 16, 16, 20, 25, 30, 30};
    /** the placeholder text of search fields is never larger than this, in sp */
    static final float SEARCH_HINT_MAX_SP = 16f;

    /** emoji in the message input (1.35 times its text), in sp */
    static final float[] INPUT_EMOJI_SP = {21.6f, 21.6f, 21.6f, 27f, 33.75f, 40.5f, 40.5f};

    // ------------------------------------------------------------------
    // main list and the friend picker
    // ------------------------------------------------------------------

    /** name of a friend, conference or group in the main list and in the picker, in sp */
    static final float[] MAIN_LIST_NAME_SP = {13f, 13f, 13f, 16f, 21.333334f, 26f, 26f};

    /**
     * name of a friend, conference or group in the main list ("main screen"), in sp.
     * A bit larger than MAIN_LIST_NAME_SP: the main list is the screen the user
     * sees all the time, it must be very easy to read.
     */
    static final float[] MAIN_SCREEN_NAME_SP = {14f, 14.5f, 15f, 17.5f, 22.5f, 27f, 28f};

    /**
     * All other text of the main list and the picker follows the setting at half
     * the rate of the name: its base size (below) times this factor.
     */
    static final float[] MAIN_LIST_SMALL_TEXT_FACTOR = {0.85f, 0.85f, 0.8666667f, 1f, 1.1666667f, 1.3333333f, 1.5f};

    /** main list: status message, base size in sp (times MAIN_LIST_SMALL_TEXT_FACTOR) */
    static final float MAIN_LIST_STATUS_BASE_SP = 13f;
    /** main list: last message line and time, base size in sp */
    static final float MAIN_LIST_LAST_LINE_BASE_SP = 11f;
    /** picker: section title ("Pinned", "Online", "Offline"), base size in sp */
    static final float PICKER_SECTION_BASE_SP = 13f;
    /** picker: the line under the name ("Online - 1A2B3C"), base size in sp */
    static final float PICKER_SUB_TEXT_BASE_SP = 13f;
    /** picker: the "Group" tag, base size in sp */
    static final float PICKER_TAG_BASE_SP = 11f;

    private TextSizes()
    {
    }

    /** the step of the setting "Font size", always a valid index of a table with this length */
    static int step(final int table_length)
    {
        int index = MainActivity.PREF_GLOBAL_FONT_SIZE_DEFAULT;
        try
        {
            index = MainActivity.PREF__global_font_size;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        if (index < 0)
        {
            index = 0;
        }
        if (index >= table_length)
        {
            index = table_length - 1;
        }
        return index;
    }

    /** the value of this table for the current setting "Font size" */
    static int get(final int[] table)
    {
        return table[step(table.length)];
    }

    /** the value of this table for the current setting "Font size" */
    static float get(final float[] table)
    {
        return table[step(table.length)];
    }

    /**
     * All search fields of the app use the size of the message input box
     * (INPUT_TEXT_SP), so typing looks the same everywhere.
     */
    static void apply_search_text_size(final android.widget.TextView field)
    {
        try
        {
            if (field != null)
            {
                field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, get(INPUT_TEXT_SP));
                field.setHint(search_hint(field.getHint()));
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * The placeholder text of a search field: never larger than SEARCH_HINT_MAX_SP,
     * so it still fits into the field at a large font size. What the user types
     * keeps the size of the message input box.
     */
    static CharSequence search_hint(final CharSequence hint)
    {
        try
        {
            if ((hint == null) || (hint.length() == 0))
            {
                return hint;
            }
            final float size_sp = Math.min(get(INPUT_TEXT_SP), SEARCH_HINT_MAX_SP);
            final android.text.SpannableString small = new android.text.SpannableString(hint.toString());
            final int size_px = Math.round(android.util.TypedValue.applyDimension(
                    android.util.TypedValue.COMPLEX_UNIT_SP, size_sp,
                    android.content.res.Resources.getSystem().getDisplayMetrics()));
            small.setSpan(new android.text.style.AbsoluteSizeSpan(size_px, false), 0, small.length(),
                          android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return small;
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return hint;
        }
    }

    /** main list and picker: a small text size, base size times MAIN_LIST_SMALL_TEXT_FACTOR, in sp */
    static float main_list_small_sp(final float base_sp)
    {
        return base_sp * get(MAIN_LIST_SMALL_TEXT_FACTOR);
    }
}
