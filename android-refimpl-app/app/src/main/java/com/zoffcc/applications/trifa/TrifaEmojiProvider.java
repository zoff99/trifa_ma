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

import com.vanniktech.emoji.EmojiProvider;
import com.vanniktech.emoji.emoji.Emoji;
import com.vanniktech.emoji.emoji.EmojiCategory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import androidx.annotation.NonNull;

/**
 * Gives the emoji library (the emoji picker and the text views) all emojis. It reads them from
 * assets/emoji/emoji_list.txt, that file is made by tools/update_emojis.sh
 * <p>
 * So the emojis can get updated without a newer version of the emoji library.
 */
final class TrifaEmojiProvider implements EmojiProvider
{
    private static final String TAG = "trifa.TrifaEmojiProvider";

    private static final String LIST_FILE = "emoji/emoji_list.txt";
    // the lines of the list look like this. the parts have one space between them
    //   C smileysandpeople              the next emojis are in this tab
    //   E 1F44B 31 12 wave              an emoji, column and row of its picture, short names
    //   V 1F44B-1F3FB 31 13             the emoji of the E line above in another skin color
    private static final String LINE_TAB = "C";
    private static final String LINE_EMOJI = "E";
    private static final String LINE_VARIANT = "V";
    private static final String BETWEEN_PARTS = " ";
    private static final String BETWEEN_CODEPOINTS = "-";
    private static final String BETWEEN_SHORT_NAMES = ",";
    private static final int PART_KIND = 0;
    private static final int PART_CODEPOINTS = 1;
    private static final int PART_COLUMN = 2;
    private static final int PART_ROW = 3;
    private static final int PART_SHORT_NAMES = 4;
    private static final int PARTS_MIN = 4;
    private static final int HEX = 16;
    private static final int MAX_COLUMN_OR_ROW = 999;
    // only used if the list can not be read, the emoji library needs at least one emoji
    private static final int FALLBACK_EMOJI = 0x1F642;

    private final Tab[] tabs = new Tab[]{
            new Tab("smileysandpeople", R.drawable.emoji_google_category_smileysandpeople,
                    R.string.emoji_tab_smileysandpeople),
            new Tab("animalsandnature", R.drawable.emoji_google_category_animalsandnature,
                    R.string.emoji_tab_animalsandnature),
            new Tab("foodanddrink", R.drawable.emoji_google_category_foodanddrink, R.string.emoji_tab_foodanddrink),
            new Tab("activities", R.drawable.emoji_google_category_activities, R.string.emoji_tab_activities),
            new Tab("travelandplaces", R.drawable.emoji_google_category_travelandplaces,
                    R.string.emoji_tab_travelandplaces),
            new Tab("objects", R.drawable.emoji_google_category_objects, R.string.emoji_tab_objects),
            new Tab("symbols", R.drawable.emoji_google_category_symbols, R.string.emoji_tab_symbols),
            new Tab("flags", R.drawable.emoji_google_category_flags, R.string.emoji_tab_flags)};

    // what the line that is read at the moment belongs to
    private Tab current_tab = null;
    private String[] current_emoji = null;
    private final List<Emoji> current_variants = new ArrayList<>();

    TrifaEmojiProvider(final Context context)
    {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(context.getAssets().open(LIST_FILE), StandardCharsets.US_ASCII)))
        {
            String line = reader.readLine();
            while (line != null)
            {
                read_line(line);
                line = reader.readLine();
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "read list:EE:" + e.getMessage());
        }
        finish_current_emoji();
    }

    @NonNull
    @Override
    public EmojiCategory[] getCategories()
    {
        final List<EmojiCategory> with_emojis = new ArrayList<>();
        for (final Tab tab : tabs)
        {
            if (!tab.emojis.isEmpty())
            {
                with_emojis.add(tab);
            }
        }

        if (with_emojis.isEmpty())
        {
            // HINT: this should never happen. without any emoji the emoji library crashes
            tabs[0].emojis.add(new TrifaEmoji(new int[]{FALLBACK_EMOJI}, new String[0], 0, 0));
            with_emojis.add(tabs[0]);
        }
        return with_emojis.toArray(new EmojiCategory[0]);
    }

    /** A line that is not understood is left out, the other lines are still used. */
    private void read_line(final String line)
    {
        try
        {
            final String[] parts = line.split(BETWEEN_PARTS);
            if (LINE_TAB.equals(parts[PART_KIND]))
            {
                finish_current_emoji();
                current_tab = tab_with_name(parts[PART_CODEPOINTS]);
            }
            else if ((LINE_EMOJI.equals(parts[PART_KIND])) && (parts.length >= PARTS_MIN))
            {
                finish_current_emoji();
                current_emoji = parts;
            }
            else if ((LINE_VARIANT.equals(parts[PART_KIND])) && (parts.length >= PARTS_MIN) &&
                     (current_emoji != null))
            {
                current_variants.add(make_emoji(parts, new Emoji[0]));
            }
        }
        catch (Exception e)
        {
            // HINT: the emoji is not logged, it is enough to know that a line is bad
            Log.i(TAG, "read_line:EE:" + e.getClass().getSimpleName());
        }
    }

    /** An emoji can only be made when all its variants are known, that is at the next emoji or tab. */
    private void finish_current_emoji()
    {
        try
        {
            if ((current_emoji != null) && (current_tab != null))
            {
                current_tab.emojis.add(make_emoji(current_emoji, current_variants.toArray(new Emoji[0])));
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "finish_current_emoji:EE:" + e.getClass().getSimpleName());
        }
        current_emoji = null;
        current_variants.clear();
    }

    private static TrifaEmoji make_emoji(final String[] parts, final Emoji[] variants)
    {
        final String[] hex_codepoints = parts[PART_CODEPOINTS].split(BETWEEN_CODEPOINTS);
        final int[] codepoints = new int[hex_codepoints.length];
        for (int i = 0; i < hex_codepoints.length; i++)
        {
            codepoints[i] = Integer.parseInt(hex_codepoints[i], HEX);
            if (!Character.isValidCodePoint(codepoints[i]))
            {
                throw new IllegalArgumentException("bad codepoint");
            }
        }

        final int column = Integer.parseInt(parts[PART_COLUMN]);
        final int row = Integer.parseInt(parts[PART_ROW]);
        if ((column < 0) || (column > MAX_COLUMN_OR_ROW) || (row < 0) || (row > MAX_COLUMN_OR_ROW))
        {
            throw new IllegalArgumentException("bad column or row");
        }

        String[] short_names = new String[0];
        if (parts.length > PART_SHORT_NAMES)
        {
            short_names = parts[PART_SHORT_NAMES].split(BETWEEN_SHORT_NAMES);
        }
        return new TrifaEmoji(codepoints, short_names, column, row, variants);
    }

    private Tab tab_with_name(final String name)
    {
        for (final Tab tab : tabs)
        {
            if (tab.name.equals(name))
            {
                return tab;
            }
        }
        // the emojis of an unknown tab are left out
        return null;
    }

    /** One tab of the emoji picker. */
    private static final class Tab implements EmojiCategory
    {
        final String name;
        final int icon;
        final int title;
        final List<Emoji> emojis = new ArrayList<>();

        Tab(final String name, final int icon, final int title)
        {
            this.name = name;
            this.icon = icon;
            this.title = title;
        }

        @NonNull
        @Override
        public Emoji[] getEmojis()
        {
            return emojis.toArray(new Emoji[0]);
        }

        @Override
        public int getIcon()
        {
            return icon;
        }

        @Override
        public int getCategoryName()
        {
            return title;
        }
    }
}
