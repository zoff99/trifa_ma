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

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;

import com.vanniktech.emoji.RecentEmoji;
import com.vanniktech.emoji.RecentEmojiManager;
import com.vanniktech.emoji.emoji.Emoji;

import java.util.Collection;

/**
 * The list of the last used emojis. All emoji pickers share this one list, or else a removed
 * emoji would come back from the list of another picker. Only use it on the UI thread.
 */
final class LastUsedEmojis implements RecentEmoji
{
    // HINT: these are the same as in RecentEmojiManager of the emoji library.
    //       saved is "emoji;time~emoji;time~emoji;time"
    private static final String PREFERENCE_NAME = "emoji-recent-manager";
    private static final String PREFERENCE_KEY = "recent-emojis";
    private static final String BETWEEN_EMOJIS = "~";
    private static final String BEFORE_TIME = ";";

    // HINT: this is the application context, it can not leak an activity
    @SuppressLint("StaticFieldLeak")
    private static LastUsedEmojis shared_list = null;

    private final Context context;
    private RecentEmojiManager library_list;

    private LastUsedEmojis(final Context context)
    {
        this.context = context;
        library_list = new RecentEmojiManager(context);
    }

    static LastUsedEmojis get(final Context context)
    {
        if (shared_list == null)
        {
            shared_list = new LastUsedEmojis(context.getApplicationContext());
        }
        return shared_list;
    }

    @Override
    public Collection<Emoji> getRecentEmojis()
    {
        return library_list.getRecentEmojis();
    }

    @Override
    public void addEmoji(final Emoji emoji)
    {
        // HINT: this loads the saved list, or else the new emoji would replace the whole list
        library_list.getRecentEmojis();
        library_list.addEmoji(emoji);
    }

    @Override
    public void persist()
    {
        library_list.persist();
    }

    void remove(final Emoji emoji)
    {
        // the emojis that were used since the last save must not get lost
        library_list.persist();

        final StringBuilder remaining = new StringBuilder();
        for (final String entry : preferences().getString(PREFERENCE_KEY, "").split(BETWEEN_EMOJIS))
        {
            if ((entry.isEmpty()) || (entry.startsWith(emoji.getUnicode() + BEFORE_TIME)))
            {
                continue;
            }
            if (remaining.length() > 0)
            {
                remaining.append(BETWEEN_EMOJIS);
            }
            remaining.append(entry);
        }
        save(remaining.toString());
    }

    void remove_all()
    {
        save("");
    }

    private void save(final String emojis)
    {
        preferences().edit().putString(PREFERENCE_KEY, emojis).apply();
        // the library can not remove emojis, so it has to load the list again
        library_list = new RecentEmojiManager(context);
    }

    private SharedPreferences preferences()
    {
        return context.getSharedPreferences(PREFERENCE_NAME, Context.MODE_PRIVATE);
    }
}
