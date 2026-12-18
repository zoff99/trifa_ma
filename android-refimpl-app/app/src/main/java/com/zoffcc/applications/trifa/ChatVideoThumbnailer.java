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

import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Small thumbnails (one frame) of video files, for the Media tab and the
 * video bubbles in a chat. Each of them asks for its own size, so a video
 * can have one thumbnail per size.
 * <p>
 * Made to be safe with big, broken or hostile video files:
 * <ul>
 * <li>Android's MediaMetadataRetriever decodes the frame in the media
 * service, in its own locked down process, not inside TRIfA.</li>
 * <li>The file is never loaded whole: the media service reads only the
 * pieces it needs (encrypted VFS files through VFileMediaDataSource).</li>
 * <li>The decoder scales the frame down to the tile size itself
 * (getScaledFrameAtTime, Android 8.1 and newer only). Older Android
 * versions can only give the full size frame, so they get no thumbnails.</li>
 * <li>Thumbnails are kept in RAM only, never written to disk. The cache has a
 * hard size limit and is emptied on low memory and when the tab is left.</li>
 * <li>One frame at a time, on one background thread, with a time limit.
 * A video that fails or takes too long is not tried again until the cache
 * is emptied. After too many time outs, thumbnails are switched off until
 * the app is started again.</li>
 * </ul>
 * All public methods must be called on the UI thread.
 */
public final class ChatVideoThumbnailer
{
    private static final String TAG = "trifa.VideoThumb";

    /** getScaledFrameAtTime() exists from Android 8.1 (API 27). */
    private static final int MIN_API = Build.VERSION_CODES.O_MR1;

    /** Take the frame about 1 second into the video (the very first frame is often black). */
    private static final long FRAME_TIME_US = 1000000L;
    /** If there is no frame at 1 second (very short video), take the first one. */
    private static final long FRAME_TIME_FIRST_US = 0L;

    /** RAM cache: at most this many bytes ... */
    private static final int CACHE_MAX_BYTES = 8 * 1024 * 1024;
    /** ... and at most this part of the app's memory (1/16). */
    private static final int CACHE_HEAP_DIVISOR = 16;

    /** One thumbnail bigger than this is thrown away (it should never happen). */
    private static final int MAX_BITMAP_BYTES = 2 * 1024 * 1024;

    /** Time limit for one frame, in ms. */
    private static final long FRAME_TIMEOUT_MS = 10000L;

    /**
     * A frame that runs into the time limit leaves its thread behind
     * (a native call can not be stopped). After this many, no more thumbnails.
     */
    private static final int MAX_STUCK_THREADS = 2;

    /** At most this many callers wait for the same thumbnail, so the list can never grow without end. */
    private static final int MAX_WAITING_CALLERS = 8;

    /** Stands between the size and the path in a key, see key_of(). */
    private static final String KEY_SEPARATOR = ":";

    /**
     * At most this many different thumbnail sizes are remembered (the app
     * uses two). With more than that the cache starts over.
     */
    private static final int MAX_KNOWN_SIZES = 4;

    /** Told on the UI thread when a thumbnail is ready. */
    public interface Callback
    {
        void on_thumbnail(String path, Bitmap bitmap);
    }

    /** Asked on the background thread right before decoding: is the thumbnail still needed? */
    public interface Wanted
    {
        boolean still_wanted(String path);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Thumbnails in RAM, by size and file path (see key_of()). Only used on the UI thread. */
    private static LruCache<String, Bitmap> cache = null;

    /** The thumbnail sizes that were asked for so far. Only used on the UI thread. */
    private static final TreeSet<Integer> known_sizes = new TreeSet<>();

    /** Files that gave no thumbnail (error or time out). Only used on the UI thread. */
    private static final Set<String> failed = new HashSet<>();

    /**
     * Thumbnails waiting or being decoded right now, by size and file path
     * (see key_of()), each with the callers that wait for it. Only used on
     * the UI thread.
     */
    private static final Map<String, ArrayList<Callback>> pending = new HashMap<>();

    /** Takes the jobs one after the other and watches the time limit. */
    private static final ExecutorService control = Executors.newSingleThreadExecutor();

    /** Decodes the frames. Replaced by a new thread when one gets stuck. */
    private static ExecutorService decoder = Executors.newSingleThreadExecutor();

    /** Number of decoder threads that ran into the time limit. Only used on the control thread. */
    private static int stuck_threads = 0;

    /** Set when too many threads got stuck: no more thumbnails until the app restarts. */
    private static volatile boolean switched_off = false;

    private static boolean memory_listener_added = false;

    private ChatVideoThumbnailer()
    {
    }

    /** True if this Android version can make thumbnails in a safe way. */
    static boolean supported()
    {
        return (Build.VERSION.SDK_INT >= MIN_API) && (!switched_off);
    }

    /** The name of one thumbnail in the cache: its size, then the file path. */
    private static String key_of(String path, int size_px)
    {
        return size_px + KEY_SEPARATOR + path;
    }

    /** The thumbnail of exactly this size from the RAM cache, or null. */
    static Bitmap cached(String path, int size_px)
    {
        if ((path == null) || (cache == null))
        {
            return null;
        }
        return cache.get(key_of(path, size_px));
    }

    /** The biggest thumbnail of this video in the RAM cache, whatever its size, or null. */
    static Bitmap cached(String path)
    {
        try
        {
            for (Integer size_px : known_sizes.descendingSet())
            {
                final Bitmap bitmap = cached(path, size_px);
                if (bitmap != null)
                {
                    return bitmap;
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return null;
    }

    /** Notes a size that is asked for, so that cached(path) finds its thumbnails. */
    private static void remember_size(int size_px)
    {
        if (known_sizes.contains(size_px))
        {
            return;
        }
        if (known_sizes.size() >= MAX_KNOWN_SIZES)
        {
            // should never happen (the app uses two sizes): start over, never grow without end
            known_sizes.clear();
            if (cache != null)
            {
                cache.evictAll();
            }
        }
        known_sizes.add(size_px);
    }

    /** True if this file gave no thumbnail before (it is not tried again). */
    static boolean has_failed(String path)
    {
        return (path != null) && failed.contains(path);
    }

    /**
     * Empties the RAM cache and forgets the failed files.
     * The bitmaps are not recycled: an ImageView may still show one.
     */
    static void clear()
    {
        try
        {
            if (cache != null)
            {
                cache.evictAll();
            }
            failed.clear();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Asks for the thumbnail of one video. The callback gets it on the UI
     * thread, or gets null if there is none. Nothing happens for a file
     * that failed before. If the file is already waiting, this caller is
     * told too when the thumbnail is ready.
     *
     * @param size_px the thumbnail fits into size_px x size_px (aspect ratio is kept)
     */
    static void request(Context context, final String path, final int size_px,
                        final Wanted wanted, final Callback callback)
    {
        try
        {
            if ((!supported()) || (path == null) || (callback == null))
            {
                return;
            }
            if (failed.contains(path))
            {
                return;
            }
            final String key = key_of(path, size_px);
            final ArrayList<Callback> already_waiting = pending.get(key);
            if (already_waiting != null)
            {
                // the same video shows in two places: one frame is made, both are told
                if (already_waiting.size() < MAX_WAITING_CALLERS)
                {
                    already_waiting.add(callback);
                }
                return;
            }
            final Bitmap ready = cached(path, size_px);
            if (ready != null)
            {
                callback.on_thumbnail(path, ready);
                return;
            }
            remember_size(size_px);
            final Context app_context = context.getApplicationContext();
            init(app_context);
            final ArrayList<Callback> waiting = new ArrayList<>();
            waiting.add(callback);
            pending.put(key, waiting);
            control.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    run_job(app_context, path, size_px, wanted);
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Creates the cache and listens for low memory (only once). */
    private static void init(Context app_context)
    {
        if (cache == null)
        {
            final long heap_part = Runtime.getRuntime().maxMemory() / CACHE_HEAP_DIVISOR;
            final int max_bytes = (int) Math.min(CACHE_MAX_BYTES, heap_part);
            cache = new LruCache<String, Bitmap>(max_bytes)
            {
                @Override
                protected int sizeOf(String key, Bitmap value)
                {
                    return value.getByteCount();
                }
            };
        }
        if (!memory_listener_added)
        {
            memory_listener_added = true;
            app_context.registerComponentCallbacks(new ComponentCallbacks2()
            {
                @Override
                public void onTrimMemory(int level)
                {
                    // the app goes to the background or memory gets low: free the thumbnails
                    if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                    {
                        clear();
                    }
                }

                @Override
                public void onConfigurationChanged(Configuration new_config)
                {
                }

                @Override
                public void onLowMemory()
                {
                    clear();
                }
            });
        }
    }

    /** Runs on the control thread: one frame, with the time limit. */
    private static void run_job(final Context app_context, final String path, final int size_px,
                                final Wanted wanted)
    {
        Bitmap result = null;
        boolean give_up_on_file = true;
        try
        {
            if (switched_off)
            {
                return;
            }
            if ((wanted != null) && (!wanted.still_wanted(path)))
            {
                // scrolled away meanwhile: no frame, and it may be asked for again later
                give_up_on_file = false;
                return;
            }
            final Future<Bitmap> job = decoder.submit(new java.util.concurrent.Callable<Bitmap>()
            {
                @Override
                public Bitmap call()
                {
                    return extract(app_context, path, size_px);
                }
            });
            try
            {
                result = job.get(FRAME_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            }
            catch (TimeoutException e)
            {
                // the native call can not be stopped: leave that thread and use a new one
                Log.i(TAG, "run_job:time limit reached, video gets no thumbnail");
                job.cancel(true);
                decoder.shutdownNow();
                decoder = Executors.newSingleThreadExecutor();
                stuck_threads = stuck_threads + 1;
                if (stuck_threads >= MAX_STUCK_THREADS)
                {
                    Log.i(TAG, "run_job:too many stuck frames, thumbnails switched off");
                    switched_off = true;
                }
            }
            if ((result != null) && (result.getByteCount() > MAX_BITMAP_BYTES))
            {
                // should never happen (the decoder scales down), but never keep a huge bitmap
                result = null;
            }
        }
        catch (Throwable t)
        {
            // also OutOfMemoryError: the video simply gets no thumbnail
            Log.i(TAG, "run_job:EE:" + t.getMessage());
            result = null;
        }
        finally
        {
            final Bitmap bitmap = result;
            final boolean mark_failed = (bitmap == null) && give_up_on_file;
            MAIN.post(new Runnable()
            {
                @Override
                public void run()
                {
                    finish_job(path, size_px, bitmap, mark_failed);
                }
            });
        }
    }

    /** Runs on the UI thread: stores the thumbnail and tells everybody who waits for it. */
    private static void finish_job(String path, int size_px, Bitmap bitmap, boolean mark_failed)
    {
        ArrayList<Callback> waiting = null;
        try
        {
            final String key = key_of(path, size_px);
            waiting = pending.remove(key);
            if (bitmap != null)
            {
                if (cache != null)
                {
                    cache.put(key, bitmap);
                }
            }
            else if (mark_failed)
            {
                failed.add(path);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        if (waiting == null)
        {
            return;
        }
        for (Callback callback : waiting)
        {
            // each caller on its own: an error in one must not keep the others waiting
            try
            {
                callback.on_thumbnail(path, bitmap);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }

    /**
     * Runs on the decoder thread: one scaled down frame of the video, or null.
     * The media service reads only the parts of the file it needs.
     */
    private static Bitmap extract(Context app_context, String path, int size_px)
    {
        MediaMetadataRetriever retriever = null;
        info.guardianproject.iocipher.RandomAccessFile vfs_file = null;
        try
        {
            if (Build.VERSION.SDK_INT < MIN_API)
            {
                return null;
            }
            retriever = new MediaMetadataRetriever();
            final int source = ChatVoiceWaveformExtractor.sourceOf(path);
            if (source == ChatVoiceWaveformExtractor.SOURCE_SAF)
            {
                retriever.setDataSource(app_context, Uri.parse(path));
            }
            else if (source == ChatVoiceWaveformExtractor.SOURCE_VFS)
            {
                // encrypted file: read piece by piece, never the whole file
                vfs_file = new info.guardianproject.iocipher.RandomAccessFile(path, "r");
                retriever.setDataSource(new VFileMediaDataSource(vfs_file));
            }
            else
            {
                retriever.setDataSource(path);
            }

            Bitmap frame = scaled_frame(retriever, FRAME_TIME_US, size_px);
            if (frame == null)
            {
                frame = scaled_frame(retriever, FRAME_TIME_FIRST_US, size_px);
            }
            return frame;
        }
        catch (Throwable t)
        {
            Log.i(TAG, "extract:EE:" + t.getMessage());
            return null;
        }
        finally
        {
            if (retriever != null)
            {
                try
                {
                    retriever.release();
                }
                catch (Exception ignored)
                {
                }
            }
            if (vfs_file != null)
            {
                try
                {
                    vfs_file.close();
                }
                catch (Exception ignored)
                {
                }
            }
        }
    }

    /**
     * The frame at time_us, scaled down by the decoder to fit size_px.
     * From Android 9 it asks for RGB_565, which needs half the memory.
     */
    private static Bitmap scaled_frame(MediaMetadataRetriever retriever, long time_us, int size_px)
    {
        try
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            {
                final MediaMetadataRetriever.BitmapParams params = new MediaMetadataRetriever.BitmapParams();
                params.setPreferredConfig(Bitmap.Config.RGB_565);
                return retriever.getScaledFrameAtTime(time_us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                                      size_px, size_px, params);
            }
            if (Build.VERSION.SDK_INT >= MIN_API)
            {
                return retriever.getScaledFrameAtTime(time_us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                                      size_px, size_px);
            }
        }
        catch (Throwable t)
        {
            Log.i(TAG, "scaled_frame:EE:" + t.getMessage());
        }
        return null;
    }
}
