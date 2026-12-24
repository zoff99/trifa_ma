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
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.io.BufferedInputStream;
import java.lang.ref.SoftReference;

import androidx.preference.PreferenceManager;
import info.guardianproject.iocipher.File;
import info.guardianproject.iocipher.FileInputStream;
import info.guardianproject.iocipher.FileOutputStream;
import info.guardianproject.iocipher.VirtualFileSystem;

import static com.zoffcc.applications.trifa.TRIFAGlobals.VFS_PREFIX;

/**
 * The background of the message lists: the default pattern, or a photo of the user.
 * There is one background for all chats and groups.
 * <p>
 * The photo is always the file /datadir/chatbackground/bg in the encrypted storage
 * (VFS). A new photo is first written to "bg_new" and then renamed to "bg": the old
 * photo stays in use until the new one is complete.
 */
final class ChatBackground
{
    private static final String TAG = "trifa.ChatBackground";

    // these 3 are also in HelperSettingsBackup.
    // true: use the photo, false: use the default pattern
    private static final String PREF_HAS_PHOTO = "chat_background_has_photo";
    private static final String PREF_STRETCH = "chat_background_stretch";
    private static final String PREF_DARKEN = "chat_background_darken";

    static final int DARKEN_DEFAULT_PERCENT = 10;
    // the dark theme makes every photo darker by this much more
    private static final int DARK_THEME_EXTRA_PERCENT = 30;

    private static final String VFS_BACKGROUND_DIR = "/datadir/chatbackground/";
    private static final String PHOTO_FILE = "bg";
    private static final String NEW_PHOTO_FILE = "bg_new";
    private static final int JPEG_QUALITY = 90;

    // the photo that was used last, so that a chat opens without waiting.
    // Android throws it away when the memory gets low, then it is read again
    private static SoftReference<Bitmap> last_photo = new SoftReference<>(null);
    // its own lock: the UI thread must never wait until a file is read or written
    private static final Object MEMORY_LOCK = new Object();

    private ChatBackground()
    {
    }

    // ------------------------------------------------------------------
    // the settings
    // ------------------------------------------------------------------

    private static SharedPreferences settings(final Context c)
    {
        return PreferenceManager.getDefaultSharedPreferences(c);
    }

    static boolean has_photo(final Context c)
    {
        try
        {
            return settings(c).getBoolean(PREF_HAS_PHOTO, false);
        }
        catch (Exception e)
        {
            return false;
        }
    }

    static boolean is_stretch(final Context c)
    {
        try
        {
            return settings(c).getBoolean(PREF_STRETCH, false);
        }
        catch (Exception e)
        {
            return false;
        }
    }

    static int darken_percent(final Context c)
    {
        try
        {
            return settings(c).getInt(PREF_DARKEN, DARKEN_DEFAULT_PERCENT);
        }
        catch (Exception e)
        {
            return DARKEN_DEFAULT_PERCENT;
        }
    }

    /** Saves how the photo is shown. */
    static void save_look(final Context c, final boolean stretch, final int darken_percent)
    {
        settings(c).edit().putBoolean(PREF_STRETCH, stretch).putInt(PREF_DARKEN, darken_percent).apply();
    }

    // ------------------------------------------------------------------
    // the photo file. Do not call these on the UI thread
    // ------------------------------------------------------------------

    /** @return the saved photo, or null if there is none, or if the file is missing or broken */
    static synchronized Bitmap load_photo(final Context c)
    {
        if (!has_photo(c))
        {
            return null;
        }
        final Bitmap photo_in_memory = photo_in_memory();
        if (photo_in_memory != null)
        {
            return photo_in_memory;
        }

        try
        {
            if (!VirtualFileSystem.get().isMounted())
            {
                return null;
            }
            try (BufferedInputStream in = new BufferedInputStream(
                    new FileInputStream(new File(directory(), PHOTO_FILE))))
            {
                final Bitmap photo = BitmapFactory.decodeStream(in);
                keep_in_memory(photo);
                return photo;
            }
        }
        catch (Throwable t)
        {
            // also catches OutOfMemoryError
            Log.i(TAG, "load_photo:EE:" + t.getMessage());
            return null;
        }
    }

    /** @return true if the photo is saved and in use now, false if it could not be saved */
    static synchronized boolean save_photo(final Context c, final Bitmap photo)
    {
        try
        {
            if (!VirtualFileSystem.get().isMounted())
            {
                return false;
            }
            directory().mkdirs();
            final File new_file = new File(directory(), NEW_PHOTO_FILE);
            // renameTo() replaces the old photo in one step
            if ((write_photo(new_file, photo)) && (new_file.renameTo(new File(directory(), PHOTO_FILE))))
            {
                keep_in_memory(photo);
                delete_all_files_except(PHOTO_FILE);
                return settings(c).edit().putBoolean(PREF_HAS_PHOTO, true).commit();
            }
            new_file.delete();
        }
        catch (Throwable t)
        {
            Log.i(TAG, "save_photo:EE:" + t.getMessage());
        }
        return false;
    }

    private static boolean write_photo(final File file, final Bitmap photo)
    {
        try (FileOutputStream out = new FileOutputStream(file))
        {
            final boolean written = photo.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out);
            out.flush();
            return written;
        }
        catch (Exception e)
        {
            Log.i(TAG, "write_photo:EE:" + e.getMessage());
            return false;
        }
    }

    /** Back to the default pattern. The photo is deleted. */
    static synchronized void remove_photo(final Context c)
    {
        try
        {
            settings(c).edit().remove(PREF_HAS_PHOTO).commit();
            keep_in_memory(null);
            new File(directory(), PHOTO_FILE).delete();
            // also what an interrupted save may have left behind
            delete_all_files_except("");
            if (is_photo_file_there())
            {
                Log.i(TAG, "remove_photo:the photo could not be deleted");
            }
        }
        catch (Throwable t)
        {
            Log.i(TAG, "remove_photo:EE:" + t.getMessage());
        }
    }

    /** The setting can be on without the file, for example if the file was deleted in the storage browser. */
    static boolean is_photo_file_there()
    {
        try
        {
            return (VirtualFileSystem.get().isMounted()) && (new File(directory(), PHOTO_FILE).length() > 0);
        }
        catch (Throwable t)
        {
            Log.i(TAG, "is_photo_file_there:EE:" + t.getMessage());
            return false;
        }
    }

    private static File directory()
    {
        return new File(VFS_PREFIX + VFS_BACKGROUND_DIR);
    }

    private static void delete_all_files_except(final String file_name)
    {
        try
        {
            if (!VirtualFileSystem.get().isMounted())
            {
                return;
            }
            final File[] files = directory().listFiles();
            if (files == null)
            {
                return;
            }
            for (File file : files)
            {
                if (!file.getName().equals(file_name))
                {
                    file.delete();
                }
            }
        }
        catch (Throwable t)
        {
            Log.i(TAG, "delete_all_files_except:EE:" + t.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // the photo in memory
    // ------------------------------------------------------------------

    private static void keep_in_memory(final Bitmap photo)
    {
        synchronized (MEMORY_LOCK)
        {
            last_photo = new SoftReference<>(photo);
        }
    }

    private static Bitmap photo_in_memory()
    {
        synchronized (MEMORY_LOCK)
        {
            return last_photo.get();
        }
    }

    // ------------------------------------------------------------------
    // show it
    // ------------------------------------------------------------------

    /** Shows the saved background on this view: the photo, or the default pattern. */
    static void show_on(final View view)
    {
        try
        {
            final Context c = view.getContext();
            if (!has_photo(c))
            {
                show_default(view);
                return;
            }

            final Bitmap photo = photo_in_memory();
            if (photo != null)
            {
                show_photo(view, photo, is_stretch(c), darken_percent(c));
                return;
            }

            // a plain color until the photo is loaded
            view.setBackgroundResource(ChatUI.night(c) ? R.color.chat_canvas_dark : R.color.chat_canvas);
            load_and_show(view);
        }
        catch (Exception e)
        {
            Log.i(TAG, "show_on:EE:" + e.getMessage());
        }
    }

    private static void load_and_show(final View view)
    {
        final Context c = view.getContext();
        final Handler ui = new Handler(Looper.getMainLooper());
        new Thread()
        {
            @Override
            public void run()
            {
                final Bitmap photo = load_photo(c);
                ui.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        if (photo != null)
                        {
                            show_photo(view, photo, is_stretch(c), darken_percent(c));
                        }
                        else
                        {
                            show_default(view);
                        }
                    }
                });
            }
        }.start();
    }

    static void show_default(final View view)
    {
        try
        {
            view.setBackgroundResource(R.drawable.chat_canvas);
        }
        catch (Exception e)
        {
            Log.i(TAG, "show_default:EE:" + e.getMessage());
        }
    }

    static void show_photo(final View view, final Bitmap photo, final boolean stretch, final int darken_percent)
    {
        try
        {
            int percent = darken_percent;
            if (ChatUI.night(view.getContext()))
            {
                percent = percent + DARK_THEME_EXTRA_PERCENT;
            }
            view.setBackground(new ChatBackgroundDrawable(photo, stretch, percent));
        }
        catch (Exception e)
        {
            Log.i(TAG, "show_photo:EE:" + e.getMessage());
        }
    }
}
