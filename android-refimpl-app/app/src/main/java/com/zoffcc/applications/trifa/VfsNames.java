/*
 * VFS browser (encrypted storage browser).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import com.zoffcc.applications.sorm.FriendList;

import java.util.concurrent.ConcurrentHashMap;

import static com.zoffcc.applications.trifa.ToxVars.TOX_PUBLIC_KEY_SIZE;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/**
 * Turns the folder names of the VFS into readable names.
 * A folder named like a friend public key shows the friend name
 * (or the alias). Results are cached, because the database lookup is
 * slow when it is done for thousands of files.
 * Safe to call from background threads.
 */
final class VfsNames
{
    private static final ConcurrentHashMap<String, String> cache = new ConcurrentHashMap<>();

    private VfsNames()
    {
    }

    static String display_name_for_dir(String dir_name)
    {
        if (dir_name == null)
        {
            return "";
        }
        if (dir_name.length() != (TOX_PUBLIC_KEY_SIZE * 2))
        {
            return dir_name;
        }

        final String cached = cache.get(dir_name);
        if (cached != null)
        {
            return cached;
        }

        String result = dir_name;
        try
        {
            final FriendList friend = orma.selectFromFriendList().tox_public_key_stringEq(dir_name).toList().get(0);
            result = friend.name;
            if ((friend.alias_name != null) && (friend.alias_name.length() > 0))
            {
                result = friend.alias_name;
            }
            if ((result == null) || (result.length() == 0))
            {
                result = dir_name;
            }
        }
        catch (Exception e)
        {
            // not a friend (any more): keep the key as the name
        }
        cache.put(dir_name, result);
        return result;
    }

    /**
     * Forget the cached names, e.g. after a friend was renamed.
     */
    static void clear_cache()
    {
        cache.clear();
    }
}
