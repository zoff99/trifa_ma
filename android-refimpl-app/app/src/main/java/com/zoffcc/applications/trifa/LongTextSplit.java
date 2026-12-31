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

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;

/**
 * Cuts a text that is too long for one Tox message into several parts.
 * <p>
 * The limits of Tox are in bytes (UTF-8), not in characters: an "a" needs 1 byte, an emoji 4 or more.
 * <p>
 * A part ends between two words, if possible. It never ends in the middle of a letter or an emoji.
 * The spaces and line breaks at the place of the cut are left out.
 */
final class LongTextSplit
{
    // a longer text can not be sent
    static final int PARTS_MAX = 10;

    // most bytes that one Java char can need in UTF-8
    private static final int BYTES_PER_CHAR_MAX = 3;
    // look at so many chars after the cut, to see if an emoji (made of many chars) goes on there
    private static final int LOOK_AHEAD_CHARS = 32;
    private static final long PAUSE_BETWEEN_PARTS_MS = 20;

    private final String text;
    private final int max_bytes;
    // what to send
    private final List<String> parts = new ArrayList<>();
    // the place in the text where each part starts
    private final List<Integer> starts = new ArrayList<>();
    // the place in the text where it is too much for PARTS_MAX messages
    private int too_much_start;

    LongTextSplit(final String text_, final int max_bytes_)
    {
        text = (text_ == null) ? "" : text_;
        max_bytes = max_bytes_;
        too_much_start = text.length();
        cut();
    }

    List<String> get_parts()
    {
        return parts;
    }

    int count()
    {
        return parts.size();
    }

    /** true: the text needs more than PARTS_MAX messages. */
    boolean is_too_long()
    {
        return too_much_start < text.length();
    }

    /** So many chars of the text fit into one message. */
    int chars_for_one_message()
    {
        return find_most(0);
    }

    int get_too_much_start()
    {
        return too_much_start;
    }

    /** The text that is left, when only the first parts were sent. */
    String text_after(final int sent_parts)
    {
        if (sent_parts >= starts.size())
        {
            return "";
        }
        return text.substring(starts.get(sent_parts));
    }

    /**
     * Call this before every part, except the first one.
     * Most times in Tox messages are only in seconds. So the parts must really be sent
     * one after the other, to arrive in the right order.
     */
    static void wait_before_next_part()
    {
        try
        {
            Thread.sleep(PAUSE_BETWEEN_PARTS_MS);
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
    }

    private void cut()
    {
        int start = 0;
        while (start < text.length())
        {
            if (parts.size() >= PARTS_MAX)
            {
                too_much_start = start;
                return;
            }

            final int end = find_end(start);
            String part = text.substring(start, end);
            if (end < text.length())
            {
                part = without_spaces_at_end(part);
            }
            // a part with only spaces is not sent
            if (!part.isEmpty())
            {
                parts.add(part);
                starts.add(start);
            }
            start = end;
            while ((start < text.length()) && (Character.isWhitespace(text.charAt(start))))
            {
                start = start + 1;
            }
        }
    }

    /** Where does the part end, that begins at start? */
    private int find_end(final int start)
    {
        final int most = find_most(start);
        if ((most >= text.length()) || (Character.isWhitespace(text.charAt(most))))
        {
            return most;
        }

        // go back to the last space. but not too far, or the part gets very short
        final int back_max = start + ((most - start) / 2);
        for (int i = most - 1; i > back_max; i--)
        {
            if (Character.isWhitespace(text.charAt(i)))
            {
                return i;
            }
        }
        return find_letter_end(start, most);
    }

    /** As much text as fits into max_bytes. */
    private int find_most(final int start)
    {
        if (((long) (text.length() - start) * BYTES_PER_CHAR_MAX) <= max_bytes)
        {
            return text.length();
        }

        int bytes = 0;
        int i = start;
        while (i < text.length())
        {
            final int code_point = text.codePointAt(i);
            bytes = bytes + utf8_bytes(code_point);
            if (bytes > max_bytes)
            {
                return i;
            }
            i = i + Character.charCount(code_point);
        }
        return i;
    }

    /** No space found: do not cut a letter with accents, or an emoji that is made of several emojis. */
    private int find_letter_end(final int start, final int most)
    {
        final int look_end = Math.min(text.length(), most + LOOK_AHEAD_CHARS);
        final BreakIterator letters = BreakIterator.getCharacterInstance();
        letters.setText(text.substring(start, look_end));
        if (letters.isBoundary(most - start))
        {
            return most;
        }
        final int letter_start = letters.preceding(most - start);
        if (letter_start > 0)
        {
            return start + letter_start;
        }
        return most;
    }

    private static int utf8_bytes(final int code_point)
    {
        if (code_point < 0x80)
        {
            return 1;
        }
        if (code_point < 0x800)
        {
            return 2;
        }
        if (code_point < 0x10000)
        {
            return 3;
        }
        return 4;
    }

    private static String without_spaces_at_end(final String part)
    {
        int end = part.length();
        while ((end > 0) && (Character.isWhitespace(part.charAt(end - 1))))
        {
            end = end - 1;
        }
        return part.substring(0, end);
    }
}
