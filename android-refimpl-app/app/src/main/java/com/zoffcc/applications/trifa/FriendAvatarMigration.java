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

import android.util.Log;

import com.zoffcc.applications.sorm.FriendList;

import info.guardianproject.iocipher.File;
import info.guardianproject.iocipher.VirtualFileSystem;

import static com.zoffcc.applications.trifa.HelperGeneric.get_g_opts;
import static com.zoffcc.applications.trifa.HelperGeneric.set_g_opts;
import static com.zoffcc.applications.trifa.MainActivity.VFS_ENCRYPT;
import static com.zoffcc.applications.trifa.TRIFAGlobals.FRIEND_AVATAR_FILENAME;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VFS_FILE_DIR;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VFS_FRIEND_AVATAR_DIR;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VFS_PREFIX;

/**
 * Moves the avatars of all friends to their own directory in the encrypted storage (VFS).
 * <p>
 * Old: /datadir/files/PUBKEY/_____xyz____avatar.png
 * New: /datadir/avatars/PUBKEY/_____xyz____avatar.png
 * <p>
 * This is done once. "Done" is saved in the database, and not in the app settings:
 * the database and the VFS are always exported and imported together. So after the
 * import of an old backup the avatars of that backup are moved, too.
 * <p>
 * Step 1 moves the files, step 2 corrects the paths in the database. If the app is
 * stopped in between, or if something fails, then "done" is not saved and the next
 * start does the rest. Until then an avatar that was not moved is still shown,
 * because the database still has its old path.
 */
final class FriendAvatarMigration
{
    private static final String TAG = "trifa.FriendAvatarMig";

    private static final String DB_KEY_DONE = "MIGRATE_FRIEND_AVATAR_DIR_done";
    private static final String DB_VALUE_DONE = "true";

    private FriendAvatarMigration()
    {
    }

    /** Call this at app start: after the database is open and the VFS is mounted, before Tox starts. */
    static void move_avatars_once()
    {
        try
        {
            if ((!VFS_ENCRYPT) || (!VirtualFileSystem.get().isMounted()))
            {
                return;
            }
            if (DB_VALUE_DONE.equals(get_g_opts(DB_KEY_DONE)))
            {
                return;
            }

            final boolean files_ok = move_all_files();
            final boolean paths_ok = correct_all_paths();
            if ((files_ok) && (paths_ok))
            {
                set_g_opts(DB_KEY_DONE, DB_VALUE_DONE);
            }
            Log.i(TAG, "move_avatars_once:files_ok=" + files_ok + " paths_ok=" + paths_ok);
        }
        catch (Throwable t)
        {
            // the app must always start, even if this fails
            Log.i(TAG, "move_avatars_once:EE:" + t.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // step 1: the files
    // ------------------------------------------------------------------

    /** @return true if no avatar is left in the old directory */
    private static boolean move_all_files()
    {
        final File old_dir = new File(VFS_PREFIX + VFS_FILE_DIR);
        if (!old_dir.exists())
        {
            // a new installation, or no file was ever received
            return true;
        }
        final File[] friend_dirs = old_dir.listFiles();
        if (friend_dirs == null)
        {
            return false;
        }

        boolean all_ok = true;
        for (File friend_dir : friend_dirs)
        {
            if (!move_file(friend_dir))
            {
                all_ok = false;
            }
        }
        return all_ok;
    }

    /** @return true if there is no avatar in this old directory (any more) */
    private static boolean move_file(final File old_friend_dir)
    {
        try
        {
            final File old_file = new File(old_friend_dir, FRIEND_AVATAR_FILENAME);
            if (old_file.length() < 1)
            {
                return true;
            }

            final File new_friend_dir = new File(VFS_PREFIX + VFS_FRIEND_AVATAR_DIR + old_friend_dir.getName());
            final File new_file = new File(new_friend_dir, FRIEND_AVATAR_FILENAME);
            if (new_file.length() > 0)
            {
                // the friend already has a newer avatar in the new directory
                old_file.delete();
                return true;
            }

            new_friend_dir.mkdirs();
            old_file.renameTo(new_file);
            return (new_file.length() > 0);
        }
        catch (Exception e)
        {
            Log.i(TAG, "move_file:EE:" + e.getMessage());
            return false;
        }
    }

    // ------------------------------------------------------------------
    // step 2: the paths in the database
    // ------------------------------------------------------------------

    /** @return true if the paths of all moved avatars are correct */
    private static boolean correct_all_paths()
    {
        boolean all_ok = true;
        for (FriendList friend : DBHelperFriend.__db__list_friends())
        {
            if (!correct_path(friend))
            {
                all_ok = false;
            }
        }
        return all_ok;
    }

    /** @return false if the new path could not be saved */
    private static boolean correct_path(final FriendList friend)
    {
        try
        {
            if ((friend.avatar_pathname == null) || (friend.avatar_filename == null))
            {
                return true;
            }
            if (!friend.avatar_pathname.startsWith(VFS_PREFIX + VFS_FILE_DIR))
            {
                return true;
            }

            final String new_path = AvatarHelper.friend_avatar_dir(friend.tox_public_key_string);
            if (new File(new_path + friend.avatar_filename).length() > 0)
            {
                DBHelperFriend.__db__set_friend_avatar_pathname_by_pubkey(friend.tox_public_key_string, new_path);
            }
            return true;
        }
        catch (Exception e)
        {
            Log.i(TAG, "correct_path:EE:" + e.getMessage());
            return false;
        }
    }
}
