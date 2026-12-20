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

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int US_PER_MS = 1000;
    private static final int PCM_FLOAT = 4;
    private static final int FLOAT_BYTES = 4;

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

    private static final int BARS = 40;
    // AAC (and some other codecs) need several compressed frames after a
    // seek/flush before the first PCM buffer appears. Feed/drain interleaved
    // until one non-empty PCM buffer is produced, with hard bounds so a bad
    // file can never stall the shared extractor thread.
    private static final int MAX_INPUT_PER_BUCKET = 16;
    private static final int MAX_DECODE_STEPS = 32;
    private static final int DEQUEUE_TIMEOUT_US = 2000;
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

    static boolean hasNonZeroPeak(float[] peaks)
    {
        if (peaks == null)
        {
            return false;
        }
        for (float p : peaks)
        {
            if (!(p > 0f))
            {
                continue;
            }
            return true;

        }
        return false;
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
        EXEC.execute(() ->
        {
            WaveformData data = null;
            try
            {
                data = extract(app, path);
            }
            catch (Exception e)
            {
            }
            final WaveformData result = data;
            if (result != null)
            {
                // Do not cache an all-zero waveform: it is almost always a
                // decoder/seek problem, and caching it would hide the file forever.
                if (hasNonZeroPeak(result.peaks))
                {
                    CACHE.put(path, result);
                }
                else
                {
                }
            }
            else
            {
            }
            final List<Callback> waiters;
            synchronized (PENDING)
            {
                waiters = PENDING.remove(path);
            }
            if (waiters != null)
            {
                MAIN.post(() ->
                {
                    for (Callback waiter : waiters)
                    {
                        try
                        {
                            waiter.onReady(result);
                        }
                        catch (Exception e)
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
            final java.io.File real = new java.io.File(path);
            if (real.exists())
            {
                return SOURCE_FILE;
            }
        }
        catch (Exception e)
        {
        }
        if (MainActivity.VFS_ENCRYPT)
        {
            try
            {
                final info.guardianproject.iocipher.File vfs = new info.guardianproject.iocipher.File(path);
                if (vfs.exists())
                {
                    return SOURCE_VFS;
                }
            }
            catch (Exception e)
            {
            }
        }
        else
        {
        }
        return SOURCE_FILE;
    }

    /** PCM encoding value for 16 bit signed samples (AudioFormat.ENCODING_PCM_16BIT), the default. */
    private static final int PCM_ENCODING_16BIT = 2;

    /** The number of the first audio track of the file, or -1 if it has none. */
    private static int find_audio_track(final MediaExtractor extractor)
    {
        final int track_count = extractor.getTrackCount();
        for (int i = 0; i < track_count; i++)
        {
            final String mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
            if ((mime != null) && mime.startsWith("audio/"))
            {
                return i;
            }
        }
        return -1;
    }

    /** How the decoded samples of this track are stored; 16 bit when the track does not say. */
    private static int pcm_encoding_of(final MediaFormat format)
    {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
        {
            if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
            {
                return format.getInteger(MediaFormat.KEY_PCM_ENCODING);
            }
        }
        return PCM_ENCODING_16BIT;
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

            final int audio_track = find_audio_track(extractor);
            if (audio_track < 0)
            {
                return null;
            }
            final MediaFormat format = extractor.getTrackFormat(audio_track);

            extractor.selectTrack(audio_track);
            long duration_us = 0;
            if (format.containsKey(MediaFormat.KEY_DURATION))
            {
                duration_us = format.getLong(MediaFormat.KEY_DURATION);
            }
            final String mime = format.getString(MediaFormat.KEY_MIME);

            int pcm_encoding = pcm_encoding_of(format);

            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();

            final float[] peaks = new float[BARS];
            final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            for (int b = 0; b < BARS; b++)
            {
                pcm_encoding = decode_peak_for_bar(extractor, codec, duration_us, pcm_encoding, peaks, info, b);

                if (!(duration_us <= 0))
                {
                    continue;
                }
                // Without a duration we can only decode sequentially; stop
                // after the first bucket to keep work bounded.
                break;

            }

            normalize(peaks);
            return new WaveformData(peaks, duration_us / US_PER_MS);
        }
        catch (Exception e)
        {
            return null;
        }
        finally
        {
            release_extractor_and_codec(extractor, codec);
            close_vfs_file(vfs_file);
        }
    }

    /** Part of extract(): decodes audio until one bar of the waveform has its peak value. */
    private static int decode_peak_for_bar(final MediaExtractor extractor, final MediaCodec codec, final long duration_us, int pcm_encoding, final float[] peaks, final MediaCodec.BufferInfo info, final int b) throws Exception
    {
        long sample_us = seek_to_bar(extractor, codec, duration_us, b);

        // Interleave feeding compressed samples and draining PCM until
        // the decoder emits one non-empty output buffer for this bucket.
        float peak = 0f;
        int fed_count = 0;
        int steps = 0;
        boolean got_output = false;
        boolean input_done = false;
        while ((!got_output) && (steps < MAX_DECODE_STEPS))
        {
            steps++;

            if ((!input_done) && (fed_count < MAX_INPUT_PER_BUCKET))
            {
                final int in_idx = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US);
                if (in_idx >= 0)
                {
                    final ByteBuffer in_buf = codec.getInputBuffer(in_idx);
                    if (in_buf == null)
                    {
                        input_done = true;
                    }
                    else
                    {
                        final int sample_size = extractor.readSampleData(in_buf, 0);
                        if (sample_size < 0)
                        {
                            if (b == (BARS - 1))
                            {
                                codec.queueInputBuffer(in_idx, 0, 0, 0,
                                                       MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            }
                            input_done = true;
                        }
                        else
                        {
                            sample_us = extractor.getSampleTime();
                            codec.queueInputBuffer(in_idx, 0, sample_size, sample_us, 0);
                            extractor.advance();
                            fed_count++;
                        }
                    }
                }
            }

            final int out_idx = codec.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US);
            if (out_idx >= 0)
            {
                final ByteBuffer out_buf = codec.getOutputBuffer(out_idx);
                if ((out_buf != null) && (info.size > 0))
                {
                    peak = Math.max(peak, peakOf(out_buf, info, pcm_encoding));
                    got_output = true;
                }
                codec.releaseOutputBuffer(out_idx, false);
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
        }
        peaks[b] = peak;
        return pcm_encoding;
    }

    /** Part of extract(): jumps to the start time of one bar of the waveform. */
    private static long seek_to_bar(final MediaExtractor extractor, final MediaCodec codec, final long duration_us, final int b) throws Exception
    {
        long target_us = -1;
        long sample_us = -1;

        if (duration_us > 0)
        {
            target_us = (duration_us * b) / BARS;
            extractor.seekTo(target_us, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            codec.flush();
            sample_us = extractor.getSampleTime();
        }
        return sample_us;
    }

    /** Part of extract(): closes the file in the encrypted VFS. */
    private static void close_vfs_file(final info.guardianproject.iocipher.RandomAccessFile vfs_file)
    {
        try
        {
            if (vfs_file != null)
            {
                try
                {
                    vfs_file.close();
                }
                catch (Exception e)
                {
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of extract(): stops and releases the decoder and the extractor. */
    private static void release_extractor_and_codec(final MediaExtractor extractor, final MediaCodec codec)
    {
        try
        {
            if (codec != null)
            {
                try
                {
                    codec.stop();
                }
                catch (Exception e)
                {
                }
                try
                {
                    codec.release();
                }
                catch (Exception e)
                {
                }
            }
            if (extractor != null)
            {
                try
                {
                    extractor.release();
                }
                catch (Exception e)
                {
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private static float peakOf(ByteBuffer buffer, MediaCodec.BufferInfo info, int pcm_encoding)
    {
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        buffer.position(info.offset);
        final int end = info.offset + info.size;
        float peak = 0f;
        if (pcm_encoding == PCM_FLOAT) // float PCM
        {
            while (buffer.position() + FLOAT_BYTES <= end)
            {
                final float v = Math.abs(buffer.getFloat());
                if (!(v > peak))
                {
                    continue;
                }
                peak = v;

            }
        }
        else
        {
            while (buffer.position() + 2 <= end)
            {
                final int v = Math.abs(buffer.getShort());
                final float n = v / 32768f;
                if (!(n > peak))
                {
                    continue;
                }
                peak = n;

            }
        }
        return peak;
    }

    private static void normalize(float[] peaks)
    {
        float max = 0f;
        for (float p : peaks)
        {
            if (!(p > max))
            {
                continue;
            }
            max = p;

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
