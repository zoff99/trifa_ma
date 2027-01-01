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
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.util.LruCache;
import android.util.SparseArray;

import com.vanniktech.emoji.emoji.CacheKey;
import com.vanniktech.emoji.emoji.Emoji;

import java.io.InputStream;
import java.lang.ref.SoftReference;

import androidx.annotation.NonNull;

/**
 * One emoji of the emoji picker. Its picture is a small part of one of the files
 * assets/emoji/sheet_[column].png, these files are made by tools/update_emojis.sh
 */
final class TrifaEmoji extends Emoji
{
    private static final String TAG = "trifa.TrifaEmoji";

    private static final String SHEET_FILE_START = "emoji/sheet_";
    private static final String SHEET_FILE_END = ".png";
    // HINT: tools/emoji_tool.py uses the same sizes.
    //       every picture has an empty border around it, so a cell is larger than the picture
    private static final int PICTURE_SIZE_PX = 64;
    private static final int CELL_SIZE_PX = 66;
    private static final int BORDER_PX = 1;
    private static final int PICTURES_IN_CACHE = 100;
    // the emoji library wants a resource id, but it never uses it
    private static final int NO_RESOURCE = -1;

    private static final Object LOCK = new Object();
    // HINT: a sheet is about 1 MB in memory. Android can throw away sheets that are not in use
    private static final SparseArray<SoftReference<Bitmap>> SHEETS = new SparseArray<>();
    private static final LruCache<CacheKey, Bitmap> PICTURES = new LruCache<>(PICTURES_IN_CACHE);
    private static Bitmap empty_picture = null;

    private final int column;
    private final int row;

    TrifaEmoji(@NonNull final int[] codepoints, @NonNull final String[] short_names, final int column, final int row,
               final Emoji... variants)
    {
        super(codepoints, short_names, NO_RESOURCE, false, variants);
        this.column = column;
        this.row = row;
    }

    /** HINT: the emoji library also calls this from a background thread. */
    @NonNull
    @Override
    public Drawable getDrawable(final Context context)
    {
        Bitmap picture = null;
        synchronized (LOCK)
        {
            try
            {
                final CacheKey key = new CacheKey(column, row);
                picture = PICTURES.get(key);
                if (picture == null)
                {
                    picture = cut_from_sheet(context);
                    if (picture != null)
                    {
                        PICTURES.put(key, picture);
                    }
                }
            }
            catch (Exception | OutOfMemoryError e)
            {
                Log.i(TAG, "getDrawable:EE:" + e.getMessage());
            }

            if (picture == null)
            {
                picture = empty_picture();
            }
        }
        return new BitmapDrawable(context.getResources(), picture);
    }

    private Bitmap cut_from_sheet(final Context context)
    {
        final Bitmap sheet = load_sheet(context);
        final int top = (row * CELL_SIZE_PX) + BORDER_PX;
        if ((sheet == null) || (sheet.getWidth() < CELL_SIZE_PX) || (sheet.getHeight() < (top + PICTURE_SIZE_PX)))
        {
            return null;
        }
        return Bitmap.createBitmap(sheet, BORDER_PX, top, PICTURE_SIZE_PX, PICTURE_SIZE_PX);
    }

    private Bitmap load_sheet(final Context context)
    {
        final SoftReference<Bitmap> reference = SHEETS.get(column);
        Bitmap sheet = null;
        if (reference != null)
        {
            sheet = reference.get();
        }

        if (sheet == null)
        {
            final String file = SHEET_FILE_START + column + SHEET_FILE_END;
            try (InputStream in = context.getAssets().open(file))
            {
                sheet = BitmapFactory.decodeStream(in);
                SHEETS.put(column, new SoftReference<>(sheet));
            }
            catch (Exception e)
            {
                Log.i(TAG, "load_sheet:EE:" + e.getMessage());
            }
        }
        return sheet;
    }

    /** Shown if the picture can not be loaded, so that nothing crashes. */
    private static Bitmap empty_picture()
    {
        if (empty_picture == null)
        {
            empty_picture = Bitmap.createBitmap(PICTURE_SIZE_PX, PICTURE_SIZE_PX, Bitmap.Config.ARGB_8888);
        }
        return empty_picture;
    }

    @Override
    public void destroy()
    {
        synchronized (LOCK)
        {
            // HINT: the bitmaps are not recycled here, a view could still show one of them
            PICTURES.evictAll();
            SHEETS.clear();
        }
    }
}
