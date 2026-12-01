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
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Computes a small, fixed-size waveform (peak per bucket) for a voice message.
 *
 * Sources supported, all WITHOUT copying to a temp file:
 *   - encrypted VFS virtual files (incoming) via VFileMediaDataSource
 *   - Storage Framework content:// URIs (outgoing SAF) via Context+Uri
 *   - real files on disk (outgoing non-SAF) via plain path
 *
 * Large files: we do NOT decode the whole file. We seek to a fixed number of
 * evenly spaced positions and decode only a tiny window at each, so the work
 * is bounded regardless of file size.
 *
 * Many audio messages in a row: extraction runs on a single shared background
 * thread, results are kept in a small LRU cache, and callers guard with the
 * ViewHolder tag so recycled rows never receive stale waveforms.
 */
final class ChatVoiceWaveformExtractor
{
    static final class WaveformData
    {
        final float[] peaks;
        final long duration_ms;

        WaveformData(float[] peaks, long duration_ms)
        {
            this.peaks = peaks;
            this.duration_ms = duration_ms;
        }
    }

    interface Callback
    {
        void onReady(WaveformData data);
    }

    private static final String TAG = "trifa.ChatVoiceWave";
    private static final int BARS = 40;
    static final int SOURCE_FILE = 0;
    static final int SOURCE_SAF = 1;
    static final int SOURCE_VFS = 2;

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final LruCache<String, WaveformData> CACHE = new LruCache<>(64);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, List<Callback>> PENDING = new HashMap<>();

    private ChatVoiceWaveformExtractor()
    {
    }

    static void loadAsync(final Context context, final String path, final Callback callback)
    {
        if ((path == null) || (callback == null))
        {
            return;
        }

        final WaveformData cached = CACHE.get(path);
        if (cached != null)
        {
            MAIN.post(() -> callback.onReady(cached));
            return;
        }

        // Coalesce duplicate requests for the same path (many visible rows can
        // bind the same audio file during fast scrolling).
        synchronized (PENDING)
        {
            List<Callback> waiters = PENDING.get(path);
            if (waiters != null)
            {
                waiters.add(callback);
                return;
            }
            waiters = new ArrayList<>();
            waiters.add(callback);
            PENDING.put(path, waiters);
        }

        final Context app = context.getApplicationContext();
        EXEC.execute(() -> {
            WaveformData data = null;
            try
            {
                data = extract(app, path);
            }
            catch (Exception ignored)
            {
            }
            final WaveformData result = data;
            if (result != null)
            {
                CACHE.put(path, result);
            }
            final List<Callback> waiters;
            synchronized (PENDING)
            {
                waiters = PENDING.remove(path);
            }
            if (waiters != null)
            {
                MAIN.post(() -> {
                    for (Callback waiter : waiters)
                    {
                        try
                        {
                            waiter.onReady(result);
                        }
                        catch (Exception ignored)
                        {
                        }
                    }
                });
            }
        });
    }

    static int sourceOf(String path)
    {
        if (path.startsWith("content://"))
        {
            return SOURCE_SAF;
        }
        try
        {
            if (new java.io.File(path).exists())
            {
                return SOURCE_FILE;
            }
        }
        catch (Exception ignored)
        {
        }
        if (MainActivity.VFS_ENCRYPT)
        {
            try
            {
                if (new info.guardianproject.iocipher.File(path).exists())
                {
                    return SOURCE_VFS;
                }
            }
            catch (Exception ignored)
            {
            }
        }
        return SOURCE_FILE;
    }

    private static WaveformData extract(Context context, String path)
    {
        final int source = sourceOf(path);
        MediaExtractor extractor = null;
        MediaCodec codec = null;
        info.guardianproject.iocipher.RandomAccessFile vfs_file = null;
        try
        {
            extractor = new MediaExtractor();
            if (source == SOURCE_SAF)
            {
                extractor.setDataSource(context, Uri.parse(path), null);
            }
            else if (source == SOURCE_VFS)
            {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                {
                    vfs_file = new info.guardianproject.iocipher.RandomAccessFile(path, "r");
                    extractor.setDataSource(new VFileMediaDataSource(vfs_file));
                }
                else
                {
                    return null;
                }
            }
            else
            {
                extractor.setDataSource(path);
            }

            int audio_track = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++)
            {
                final MediaFormat f = extractor.getTrackFormat(i);
                final String mime = f.getString(MediaFormat.KEY_MIME);
                if ((mime != null) && mime.startsWith("audio/"))
                {
                    audio_track = i;
                    format = f;
                    break;
                }
            }
            if ((audio_track < 0) || (format == null))
            {
                return null;
            }

            extractor.selectTrack(audio_track);
            long duration_us = 0;
            if (format.containsKey(MediaFormat.KEY_DURATION))
            {
                duration_us = format.getLong(MediaFormat.KEY_DURATION);
            }
            final String mime = format.getString(MediaFormat.KEY_MIME);

            int pcm_encoding = 2; // 16-bit signed PCM default
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
            {
                if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
                {
                    pcm_encoding = format.getInteger(MediaFormat.KEY_PCM_ENCODING);
                }
            }
            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();

            final float[] peaks = new float[BARS];
            final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            for (int b = 0; b < BARS; b++)
            {
                if (duration_us > 0)
                {
                    final long target = (duration_us * b) / BARS;
                    extractor.seekTo(target, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                    codec.flush();
                }

                // Feed a few compressed samples for this bucket.
                boolean fed = false;
                for (int guard = 0; (guard < 4) && (!fed); guard++)
                {
                    final int in_idx = codec.dequeueInputBuffer(10000);
                    if (in_idx >= 0)
                    {
                        final ByteBuffer in_buf = codec.getInputBuffer(in_idx);
                        if (in_buf == null)
                        {
                            break;
                        }
                        final int sample_size = extractor.readSampleData(in_buf, 0);
                        if (sample_size < 0)
                        {
                            if (b == (BARS - 1))
                            {
                                codec.queueInputBuffer(in_idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            }
                            fed = true;
                        }
                        else
                        {
                            codec.queueInputBuffer(in_idx, 0, sample_size, extractor.getSampleTime(), 0);
                            extractor.advance();
                            fed = true;
                        }
                    }
                }

                // Drain until we get one non-empty PCM buffer, then measure its peak.
                float peak = 0f;
                for (int guard = 0; guard < 8; guard++)
                {
                    final int out_idx = codec.dequeueOutputBuffer(info, 10000);
                    if (out_idx >= 0)
                    {
                        final ByteBuffer out_buf = codec.getOutputBuffer(out_idx);
                        if ((out_buf != null) && (info.size > 0))
                        {
                            peak = Math.max(peak, peakOf(out_buf, info, pcm_encoding));
                        }
                        codec.releaseOutputBuffer(out_idx, false);
                        if (info.size > 0)
                        {
                            break;
                        }
                    }
                    else if (out_idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED)
                    {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
                        {
                            final MediaFormat out_format = codec.getOutputFormat();
                            if (out_format.containsKey(MediaFormat.KEY_PCM_ENCODING))
                            {
                                pcm_encoding = out_format.getInteger(MediaFormat.KEY_PCM_ENCODING);
                            }
                        }
                    }
                    else if (out_idx == MediaCodec.INFO_TRY_AGAIN_LATER)
                    {
                        break;
                    }
                }
                peaks[b] = peak;

                if (duration_us <= 0)
                {
                    // Without a duration we can only decode sequentially; stop
                    // after the first bucket to keep work bounded.
                    break;
                }
            }

            normalize(peaks);
            return new WaveformData(peaks, duration_us / 1000);
        }
        catch (Exception e)
        {
            return null;
        }
        finally
        {
            if (codec != null)
            {
                try
                {
                    codec.stop();
                }
                catch (Exception ignored)
                {
                }
                try
                {
                    codec.release();
                }
                catch (Exception ignored)
                {
                }
            }
            if (extractor != null)
            {
                try
                {
                    extractor.release();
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

    private static float peakOf(ByteBuffer buffer, MediaCodec.BufferInfo info, int pcm_encoding)
    {
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        buffer.position(info.offset);
        final int end = info.offset + info.size;
        float peak = 0f;
        if (pcm_encoding == 4) // float PCM
        {
            while (buffer.position() + 4 <= end)
            {
                final float v = Math.abs(buffer.getFloat());
                if (v > peak)
                {
                    peak = v;
                }
            }
        }
        else
        {
            while (buffer.position() + 2 <= end)
            {
                final int v = Math.abs(buffer.getShort());
                final float n = v / 32768f;
                if (n > peak)
                {
                    peak = n;
                }
            }
        }
        return peak;
    }

    private static void normalize(float[] peaks)
    {
        float max = 0f;
        for (float p : peaks)
        {
            if (p > max)
            {
                max = p;
            }
        }
        if (max <= 0f)
        {
            return;
        }
        for (int i = 0; i < peaks.length; i++)
        {
            // Perceptual-ish curve so quiet parts are still visible.
            peaks[i] = (float) Math.sqrt(peaks[i] / max);
        }
    }
}
