/*
 * Selection state of the main conversation list (multi select).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Keeps track of which rows of the main list are selected.
 *
 * Selection mode is active as long as at least one row is selected.
 * Rows are identified by their list key ("friend:...", "group:...",
 * "conference:..."), the same key the list adapter uses to find rows.
 * All methods are meant to be called on the main (UI) thread.
 */
final class MainListSelection
{
    /**
     * Gets told whenever the selection changes, so the bars on the
     * screen can be updated.
     */
    interface Listener
    {
        void onSelectionChanged();
    }

    private static final String KEY_PREFIX_FRIEND = "friend:";
    private static final String KEY_PREFIX_GROUP = "group:";
    private static final String KEY_PREFIX_CONFERENCE = "conference:";

    private static final Set<String> selected_keys = new LinkedHashSet<>();
    private static Listener listener = null;

    private MainListSelection()
    {
    }

    static void set_listener(Listener new_listener)
    {
        listener = new_listener;
    }

    static boolean is_active()
    {
        return !selected_keys.isEmpty();
    }

    static boolean is_selected(String key)
    {
        if (key == null)
        {
            return false;
        }
        return selected_keys.contains(key);
    }

    static int count()
    {
        return selected_keys.size();
    }

    /**
     * Copy of the selected keys, so the caller can loop over it
     * while the selection is changed.
     */
    static List<String> keys()
    {
        return new ArrayList<>(selected_keys);
    }

    static void toggle(String key)
    {
        if (key == null)
        {
            return;
        }
        if (selected_keys.contains(key))
        {
            selected_keys.remove(key);
        }
        else
        {
            selected_keys.add(key);
        }
        notify_listener();
    }

    static void add_all(List<String> keys_to_add)
    {
        if (keys_to_add == null)
        {
            return;
        }
        selected_keys.addAll(keys_to_add);
        notify_listener();
    }

    static void clear()
    {
        if (selected_keys.isEmpty())
        {
            return;
        }
        selected_keys.clear();
        notify_listener();
    }

    /**
     * True if at least one selected row is a group or a conference.
     * Those can not use "delete messages & files only".
     */
    static boolean has_group_or_conference()
    {
        for (String key : selected_keys)
        {
            if (key.startsWith(KEY_PREFIX_GROUP) || key.startsWith(KEY_PREFIX_CONFERENCE))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * True if the selection is exactly one friend.
     */
    static boolean is_single_friend()
    {
        if (selected_keys.size() != 1)
        {
            return false;
        }
        return selected_keys.iterator().next().startsWith(KEY_PREFIX_FRIEND);
    }

    private static void notify_listener()
    {
        try
        {
            if (listener != null)
            {
                listener.onSelectionChanged();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
