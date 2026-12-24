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
 * The photo is a file in the encrypted storage (VFS). Its name is in the setting
 * PREF_FILE, and an empty name means "use the default pattern". A new photo always
 * gets a new file name: the old photo stays in use until the new one is complete.
 */
final class ChatBackground
{
    private static final String TAG = "trifa.ChatBackground";

    // the file name belongs only to this phone, it is NOT in HelperSettingsBackup
    private static final String PREF_FILE = "chat_background_file";
    // these 2 are also in HelperSettingsBackup
    private static final String PREF_STRETCH = "chat_background_stretch";
    private static final String PREF_DARKEN = "chat_background_darken";

    static final int DARKEN_DEFAULT_PERCENT = 10;
    // the dark theme makes every photo darker by this much more
    private static final int DARK_THEME_EXTRA_PERCENT = 30;

    private static final String VFS_BACKGROUND_DIR = "/datadir/chatbackground/";
    private static final String FILE_EXTENSION = ".jpg";
    private static final int JPEG_QUALITY = 90;

    // the photo that was used last, so that a chat opens without waiting.
    // Android throws it away when the memory gets low, then it is read again
    private static SoftReference<Bitmap> last_photo = new SoftReference<>(null);
    private static String last_photo_file = "";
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

    private static String photo_file(final Context c)
    {
        try
        {
            return settings(c).getString(PREF_FILE, "");
        }
        catch (Exception e)
        {
            return "";
        }
    }

    static boolean has_photo(final Context c)
    {
        return !photo_file(c).isEmpty();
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

    /** @return the saved photo, or null if there is none or if it can not be read */
    static synchronized Bitmap load_photo(final Context c)
    {
        final String file_name = photo_file(c);
        if (file_name.isEmpty())
        {
            return null;
        }
        final Bitmap photo_in_memory = photo_in_memory(file_name);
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
                    new FileInputStream(new File(directory(), file_name))))
            {
                final Bitmap photo = BitmapFactory.decodeStream(in);
                keep_in_memory(file_name, photo);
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

    /** @return true if the photo is saved and in use now, false if nothing has changed */
    static synchronized boolean save_photo(final Context c, final Bitmap photo)
    {
        final String file_name = System.currentTimeMillis() + FILE_EXTENSION;
        try
        {
            if (!VirtualFileSystem.get().isMounted())
            {
                return false;
            }
            directory().mkdirs();
            final File file = new File(directory(), file_name);
            final boolean written = write_photo(file, photo);
            // only now switch to the new photo
            if ((written) && (settings(c).edit().putString(PREF_FILE, file_name).commit()))
            {
                keep_in_memory(file_name, photo);
                delete_all_files_except(file_name);
                return true;
            }
            file.delete();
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
            settings(c).edit().remove(PREF_FILE).commit();
            keep_in_memory("", null);
            delete_all_files_except("");
        }
        catch (Throwable t)
        {
            Log.i(TAG, "remove_photo:EE:" + t.getMessage());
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

    private static void keep_in_memory(final String file_name, final Bitmap photo)
    {
        synchronized (MEMORY_LOCK)
        {
            last_photo = new SoftReference<>(photo);
            last_photo_file = file_name;
        }
    }

    private static Bitmap photo_in_memory(final String file_name)
    {
        synchronized (MEMORY_LOCK)
        {
            if (last_photo_file.equals(file_name))
            {
                return last_photo.get();
            }
            return null;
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

            final Bitmap photo = photo_in_memory(photo_file(c));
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
