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
import android.util.Log;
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
 *
 * Temporary diagnostics: every log line is prefixed with "AUDIOBUBBLE: " so
 * the flat-waveform issue can be traced with: adb logcat | grep AUDIOBUBBLE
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
    private static final String LP = "AUDIOBUBBLE: ";
    private static final boolean VERBOSE_BUCKET_LOGS = true;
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

    private static void log(String message)
    {
        Log.i(TAG, LP + message);
    }

    private static void logd(String message)
    {
        Log.d(TAG, LP + message);
    }

    private static void loge(String message, Throwable t)
    {
        Log.e(TAG, LP + message, t);
    }

    static String sourceName(int source)
    {
        if (source == SOURCE_SAF)
        {
            return "SAF";
        }
        if (source == SOURCE_VFS)
        {
            return "VFS";
        }
        return "FILE";
    }

    static boolean hasNonZeroPeak(float[] peaks)
    {
        if (peaks == null)
        {
            return false;
        }
        for (float p : peaks)
        {
            if (p > 0f)
            {
                return true;
            }
        }
        return false;
    }

    static String peaksStats(float[] peaks)
    {
        if (peaks == null)
        {
            return "peaks=null";
        }
        float min = Float.MAX_VALUE;
        float max = 0f;
        int non_zero = 0;
        for (float p : peaks)
        {
            if (p < min)
            {
                min = p;
            }
            if (p > max)
            {
                max = p;
            }
            if (p > 0f)
            {
                non_zero++;
            }
        }
        if (peaks.length == 0)
        {
            min = 0f;
        }
        return "peaks.len=" + peaks.length + " min=" + min + " max=" + max + " non_zero=" + non_zero;
    }

    static void loadAsync(final Context context, final String path, final Callback callback)
    {
        if ((path == null) || (callback == null))
        {
            log("loadAsync skipped path=" + path + " callback_null=" + (callback == null));
            return;
        }

        final WaveformData cached = CACHE.get(path);
        if (cached != null)
        {
            log("loadAsync cache hit path=" + path + " duration_ms=" + cached.duration_ms
                    + " " + peaksStats(cached.peaks));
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
                log("loadAsync joined pending path=" + path + " waiters=" + waiters.size());
                return;
            }
            waiters = new ArrayList<>();
            waiters.add(callback);
            PENDING.put(path, waiters);
        }

        log("loadAsync scheduled path=" + path);
        final Context app = context.getApplicationContext();
        EXEC.execute(() -> {
            log("extract start path=" + path);
            WaveformData data = null;
            try
            {
                data = extract(app, path);
            }
            catch (Exception e)
            {
                loge("extract threw path=" + path, e);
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
                    log("extract result all-zero, not caching path=" + path);
                }
                log("extract done path=" + path + " duration_ms=" + result.duration_ms
                        + " " + peaksStats(result.peaks));
            }
            else
            {
                log("extract done path=" + path + " result=null");
            }
            final List<Callback> waiters;
            synchronized (PENDING)
            {
                waiters = PENDING.remove(path);
            }
            if (waiters != null)
            {
                log("extract notifying waiters path=" + path + " count=" + waiters.size());
                MAIN.post(() -> {
                    for (Callback waiter : waiters)
                    {
                        try
                        {
                            waiter.onReady(result);
                        }
                        catch (Exception e)
                        {
                            loge("waveform callback threw path=" + path, e);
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
            logd("sourceOf SAF path=" + path);
            return SOURCE_SAF;
        }
        try
        {
            final java.io.File real = new java.io.File(path);
            if (real.exists())
            {
                logd("sourceOf FILE path=" + path + " length=" + real.length());
                return SOURCE_FILE;
            }
            logd("sourceOf real file missing path=" + path);
        }
        catch (Exception e)
        {
            loge("sourceOf real file check failed path=" + path, e);
        }
        if (MainActivity.VFS_ENCRYPT)
        {
            try
            {
                final info.guardianproject.iocipher.File vfs = new info.guardianproject.iocipher.File(path);
                if (vfs.exists())
                {
                    logd("sourceOf VFS path=" + path + " length=" + vfs.length());
                    return SOURCE_VFS;
                }
                logd("sourceOf VFS file missing path=" + path);
            }
            catch (Exception e)
            {
                loge("sourceOf VFS check failed path=" + path, e);
            }
        }
        else
        {
            logd("sourceOf VFS_ENCRYPT=false path=" + path);
        }
        logd("sourceOf fallback FILE path=" + path);
        return SOURCE_FILE;
    }

    private static WaveformData extract(Context context, String path)
    {
        final int source = sourceOf(path);
        log("extract source=" + sourceName(source) + " path=" + path);
        MediaExtractor extractor = null;
        MediaCodec codec = null;
        info.guardianproject.iocipher.RandomAccessFile vfs_file = null;
        try
        {
            extractor = new MediaExtractor();
            if (source == SOURCE_SAF)
            {
                extractor.setDataSource(context, Uri.parse(path), null);
                log("extract setDataSource SAF ok");
            }
            else if (source == SOURCE_VFS)
            {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                {
                    vfs_file = new info.guardianproject.iocipher.RandomAccessFile(path, "r");
                    log("extract VFS opened length=" + vfs_file.length());
                    extractor.setDataSource(new VFileMediaDataSource(vfs_file));
                    log("extract setDataSource VFS ok");
                }
                else
                {
                    log("extract VFS unsupported API=" + Build.VERSION.SDK_INT);
                    return null;
                }
            }
            else
            {
                extractor.setDataSource(path);
                log("extract setDataSource FILE ok");
            }

            int audio_track = -1;
            MediaFormat format = null;
            final int track_count = extractor.getTrackCount();
            log("extract track_count=" + track_count);
            for (int i = 0; i < track_count; i++)
            {
                final MediaFormat f = extractor.getTrackFormat(i);
                final String mime = f.getString(MediaFormat.KEY_MIME);
                log("extract track[" + i + "] mime=" + mime);
                if ((mime != null) && mime.startsWith("audio/"))
                {
                    audio_track = i;
                    format = f;
                    break;
                }
            }
            if ((audio_track < 0) || (format == null))
            {
                log("extract no audio track");
                return null;
            }

            extractor.selectTrack(audio_track);
            long duration_us = 0;
            if (format.containsKey(MediaFormat.KEY_DURATION))
            {
                duration_us = format.getLong(MediaFormat.KEY_DURATION);
            }
            final String mime = format.getString(MediaFormat.KEY_MIME);
            log("extract selected track=" + audio_track + " mime=" + mime + " duration_us=" + duration_us
                    + " sample_rate=" + (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                            ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : -1)
                    + " channels=" + (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                            ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : -1));

            int pcm_encoding = 2; // 16-bit signed PCM default
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
            {
                if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
                {
                    pcm_encoding = format.getInteger(MediaFormat.KEY_PCM_ENCODING);
                }
            }
            log("extract input pcm_encoding=" + pcm_encoding);

            codec = MediaCodec.createDecoderByType(mime);
            log("extract codec created name=" + codec.getName());
            codec.configure(format, null, null, 0);
            codec.start();
            log("extract codec started");

            final float[] peaks = new float[BARS];
            final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            for (int b = 0; b < BARS; b++)
            {
                long target_us = -1;
                long sample_us = -1;
                int in_size = -1;
                int out_idx_last = -999;
                int out_size_last = -1;

                if (duration_us > 0)
                {
                    target_us = (duration_us * b) / BARS;
                    extractor.seekTo(target_us, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                    codec.flush();
                    sample_us = extractor.getSampleTime();
                }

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
                                log("extract bucket=" + b + " input buffer null in_idx=" + in_idx);
                                input_done = true;
                            }
                            else
                            {
                                final int sample_size = extractor.readSampleData(in_buf, 0);
                                in_size = sample_size;
                                if (sample_size < 0)
                                {
                                    if (b == (BARS - 1))
                                    {
                                        codec.queueInputBuffer(in_idx, 0, 0, 0,
                                                               MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                        log("extract bucket=" + b + " queued EOS");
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
                    out_idx_last = out_idx;
                    if (out_idx >= 0)
                    {
                        out_size_last = info.size;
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
                            log("extract bucket=" + b + " output format changed pcm_encoding=" + pcm_encoding
                                    + " format=" + out_format);
                        }
                    }
                }
                peaks[b] = peak;

                if (VERBOSE_BUCKET_LOGS)
                {
                    log("extract bucket=" + b + " target_us=" + target_us + " sample_us=" + sample_us
                            + " fed=" + fed_count + " steps=" + steps + " got_output=" + got_output
                            + " in_size=" + in_size + " out_idx=" + out_idx_last + " out_size=" + out_size_last
                            + " pcm_encoding=" + pcm_encoding + " peak=" + peak);
                }

                if (duration_us <= 0)
                {
                    // Without a duration we can only decode sequentially; stop
                    // after the first bucket to keep work bounded.
                    log("extract duration unknown, stopping after first bucket");
                    break;
                }
            }

            log("extract raw " + peaksStats(peaks));
            normalize(peaks);
            log("extract normalized " + peaksStats(peaks));
            return new WaveformData(peaks, duration_us / 1000);
        }
        catch (Exception e)
        {
            loge("extract failed path=" + path, e);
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
                catch (Exception e)
                {
                    logd("extract codec.stop failed: " + e);
                }
                try
                {
                    codec.release();
                }
                catch (Exception e)
                {
                    logd("extract codec.release failed: " + e);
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
                    logd("extract extractor.release failed: " + e);
                }
            }
            if (vfs_file != null)
            {
                try
                {
                    vfs_file.close();
                }
                catch (Exception e)
                {
                    logd("extract vfs_file.close failed: " + e);
                }
            }
            log("extract resources released path=" + path);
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
            log("normalize max=0, leaving peaks unchanged");
            return;
        }
        for (int i = 0; i < peaks.length; i++)
        {
            // Perceptual-ish curve so quiet parts are still visible.
            peaks[i] = (float) Math.sqrt(peaks[i] / max);
        }
    }
}
