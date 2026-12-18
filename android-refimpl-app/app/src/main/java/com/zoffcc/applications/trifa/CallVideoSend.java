package com.zoffcc.applications.trifa;

import android.os.Build;
import android.util.Log;
import java.util.Arrays;
import static com.zoffcc.applications.trifa.CallingActivity.feed_h264_encoder;
import static com.zoffcc.applications.trifa.CallingActivity.fetch_from_h264_encoder;
import static com.zoffcc.applications.trifa.CallingActivity.global_sps_pps_nal_unit_bytes;
import static com.zoffcc.applications.trifa.CallingActivity.send_sps_pps_every_x_frames;
import static com.zoffcc.applications.trifa.CallingActivity.send_sps_pps_every_x_frames_current;
import static com.zoffcc.applications.trifa.CallingActivity.set_vdelay_every_x_frames;
import static com.zoffcc.applications.trifa.CallingActivity.set_vdelay_every_x_frames_current;
import static com.zoffcc.applications.trifa.MainActivity.toxav_option_set;
import static com.zoffcc.applications.trifa.TRIFAGlobals.DEBUG_VIDEO_CAPTURE_TAG;
import static com.zoffcc.applications.trifa.ToxVars.TOXAV_OPTIONS_OPTION.TOXAV_CLIENT_VIDEO_CAPTURE_DELAY_MS;

/**
 * Sends the video of a call: color format conversion, the H264 path and the
 * frame send wrappers.
 * <p>
 * Moved out of HelperGeneric to keep that class smaller.
 */
public class CallVideoSend
{
    private static final String TAG = "trifa.CallVideoSend";

    static long video_frame_age_mean = 0;
    static int video_frame_age_values_cur_index = 0;
    final static int video_frame_age_values_cur_index_count = 10;
    static long[] video_frame_age_values = new long[video_frame_age_values_cur_index_count];
    static byte[] buf_video_send_frame = null;

    // VIDEO SENDING - ENCODING -------------------------------------------------------
    // VIDEO SENDING - ENCODING -------------------------------------------------------
    // VIDEO SENDING - ENCODING -------------------------------------------------------
    static void save_sps_pps_nal(byte[] sps_pps_nal_unit_bytes, int length)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "save_sps_pps_nal:length=" + length + " sps_pps_nal_unit_bytes=" + (sps_pps_nal_unit_bytes != null));
        }
        if (sps_pps_nal_unit_bytes != null)
        {
            global_sps_pps_nal_unit_bytes = Arrays.copyOf(sps_pps_nal_unit_bytes, length);
        }
    }

    /**
     * May this call receive our camera frames right now?
     *
     * A slot that is still ringing must not get video: the call is not
     * answered yet. A slot whose call ended has state 0 and no friend
     * number. Both are skipped, so after a hangup or a promotion we only
     * ever send to peers we are really in a call with.
     */
    private static boolean call_sends_video(Callstate call)
    {
        if (call == null)
        {
            return false;
        }

        if ((call.state == 0) || (call.friend_number < 0))
        {
            return false;
        }

        if (call.accepted_call != 1)
        {
            // still ringing
            return false;
        }

        if (call.my_video_enabled != 1)
        {
            return false;
        }
        return true;




    }

    private static int send_video_h264_age_to_all_calls(long friendnum, int w, int h, long len, int age)
    {
        int res = 0;

        for (final Callstate call : Callstate.SLOT)
        {
            if (!call_sends_video(call))
            {
                continue;
            }

            res = MainActivity.toxav_video_send_frame_h264_age(call.friend_number, w, h, len, age);
        }

        // No active call took the frame. Do NOT fall back to the friend
        // number the camera captured: after a hangup or a promotion that
        // number can belong to a call that is already gone, and we would
        // keep sending our camera to a peer we are no longer talking to.
        return res;
    }

    private static int send_video_h264_to_all_calls(long friendnum, int w, int h, long len)
    {
        int res = 0;

        for (final Callstate call : Callstate.SLOT)
        {
            if (!call_sends_video(call))
            {
                continue;
            }

            res = MainActivity.toxav_video_send_frame_h264(call.friend_number, w, h, len);
        }

        // No active call took the frame. Do NOT fall back to the friend
        // number the camera captured: after a hangup or a promotion that
        // number can belong to a call that is already gone, and we would
        // keep sending our camera to a peer we are no longer talking to.
        return res;
    }

    private static int send_video_uv_reversed_to_all_calls(long friendnum, int w, int h)
    {
        int res = 0;

        for (final Callstate call : Callstate.SLOT)
        {
            if (!call_sends_video(call))
            {
                continue;
            }

            // FLOW av-video | out | nat | toxav_video_send_frame_uv_reversed
            res = MainActivity.toxav_video_send_frame_uv_reversed(call.friend_number, w, h);
        }

        // No active call took the frame. Do NOT fall back to the friend
        // number the camera captured: after a hangup or a promotion that
        // number can belong to a call that is already gone, and we would
        // keep sending our camera to a peer we are no longer talking to.
        return res;
    }

    private static int send_video_to_all_calls(long friendnum, int w, int h)
    {
        int res = 0;

        for (final Callstate call : Callstate.SLOT)
        {
            if (!call_sends_video(call))
            {
                continue;
            }

            // FLOW av-video | out | nat | toxav_video_send_frame
            res = MainActivity.toxav_video_send_frame(call.friend_number, w, h);
        }

        // No active call took the frame. Do NOT fall back to the friend
        // number the camera captured: after a hangup or a promotion that
        // number can belong to a call that is already gone, and we would
        // keep sending our camera to a peer we are no longer talking to.
        return res;
    }

    // FLOW av-video | out | wrap | reversed UV frame -> native toxav_video_send_frame_uv_reversed
    static int toxav_video_send_frame_uv_reversed_wrapper(final byte[] buf2, final long friendnum, final int frame_width_px, final int frame_height_px, long capture_ts)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "toxav_video_send_frame_uv_reversed_wrapper:buf2.length=" + (buf2 != null ? buf2.length : 0) + " frame_width_px=" + frame_width_px + " frame_height_px=" + frame_height_px + " capture_ts=" + capture_ts);
        }
        // Log.i(TAG, "toxav_video_send_frame_uv_reversed_wrapper:all:--START--:");
        // long s_time_a = System.currentTimeMillis();

        return sendReversedVideoFrameH264(buf2, friendnum, frame_width_px, frame_height_px, capture_ts);
    }

    private static int sendReversedVideoFrameH264(byte[] buf2, long friendnum, int frame_width_px, int frame_height_px, long capture_ts)
    {
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) && (MainActivity.PREF__use_H264_hw_encoding) &&
            HelperCall.outgoing_uses_h264())
        {
            final long video_frame_age = capture_ts;

            if (Callstate.get().java_video_encoder_first_frame_in == 1)
            {
                Callstate.get().java_video_encoder_first_frame_in = 0;
                Callstate.get().java_video_encoder_delay_start_ts = System.currentTimeMillis();
            }

            final int paddedWidth = (frame_width_px + 63) & ~63;
            final int paddedBufSize = paddedWidth * frame_height_px * 3 / 2;

            final Thread new_thread = new Thread()
            {
                @Override
                public void run()
                {
                    try
                    {
                        // Log.i(TAG, "toxav_video_send_frame_uv_reversed_wrapper:feed:--START--:");
                        // long s_time = System.currentTimeMillis();

                        if (MainActivity.PREF__camera_get_preview_format.equals("YV12"))
                        {
                            if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                            {
                                Log.i(DEBUG_VIDEO_CAPTURE_TAG, "toxav_video_send_frame_uv_reversed_wrapper:new_thread:YV12:paddedWidth=" + paddedWidth + " paddedBufSize=" + paddedBufSize);
                            }
                            // FIX: Allocate buffer with padded size for H264 encoder
                            if (buf_video_send_frame == null)
                            {
                                buf_video_send_frame = new byte[paddedBufSize];
                            }
                            else if (buf_video_send_frame.length < paddedBufSize)
                            {
                                buf_video_send_frame = new byte[paddedBufSize];
                            }
                            int convYStride = frame_width_px;
                            int convUStride = (frame_width_px + 1) / 2;
                            int convVStride = (frame_width_px + 1) / 2;
                            // FIX: Pass paddedWidth so output rows are 64-aligned for H264 encoder
                            buf_video_send_frame = YV12totoNV12(buf2, buf_video_send_frame, frame_width_px,
                                                                frame_height_px, convYStride, convUStride, convVStride,
                                                                paddedWidth);
                            // FIX: Tell encoder the padded width so it reads rows correctly
                            feed_h264_encoder(buf_video_send_frame, paddedWidth, frame_height_px, video_frame_age);
                        }
                        else // (PREF__camera_get_preview_format == "NV21")
                        {
                            if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                            {
                                Log.i(DEBUG_VIDEO_CAPTURE_TAG, "toxav_video_send_frame_uv_reversed_wrapper:new_thread:NV21:paddedWidth=" + paddedWidth + " paddedBufSize=" + paddedBufSize);
                            }
                            // FIX: Allocate buffer with padded size for H264 encoder
                            if (buf_video_send_frame == null)
                            {
                                buf_video_send_frame = new byte[paddedBufSize];
                            }
                            else if (buf_video_send_frame.length < paddedBufSize)
                            {
                                buf_video_send_frame = new byte[paddedBufSize];
                            }
                            // FIX: Same - use post-rotation width as stride
                            int convYStride = frame_width_px;
                            // FIX: Pass paddedWidth so output rows are 64-aligned for H264 encoder
                            buf_video_send_frame = NV21toNV12(buf2, buf_video_send_frame, frame_width_px,
                                                              frame_height_px, convYStride, paddedWidth);
                            // FIX: Tell encoder the padded width so it reads rows correctly
                            feed_h264_encoder(buf_video_send_frame, paddedWidth, frame_height_px, video_frame_age);
                        }

                        // Log.i(TAG, "toxav_video_send_frame_uv_reversed_wrapper:feed:--END--:" + (System.currentTimeMillis() - s_time) + "ms");
                    }
                    catch (Exception e)
                    {
                        // e.printStackTrace();
                    }
                }
            };
            new_thread.start();

            final Thread new_thread2 = new Thread()
            {
                @Override
                public void run()
                {
                    try
                    {
                        // Log.i(TAG, "toxav_video_send_frame_uv_reversed_wrapper:fetch:--START--:");
                        // long s_time = System.currentTimeMillis();

                        for (int jj = 0; jj < 2; jj++)
                        {
                            CallingActivity.h264_encoder_output_data h264_out_data = fetch_from_h264_encoder();

                            if (!(h264_out_data != null))
                            {
                                continue;
                            }
                            if (h264_out_data.sps_pps != null)
                            {
                                save_sps_pps_nal(h264_out_data.sps_pps, h264_out_data.data_len);
                            }

                            if (h264_out_data.data != null)
                            {
                                MainActivity.video_buffer_2.rewind();
                                long data_length = 0;

                                if (global_sps_pps_nal_unit_bytes != null)
                                {
                                    if (send_sps_pps_every_x_frames_current >= send_sps_pps_every_x_frames)
                                    {
                                        // Log.i(TAG, "video_send_frame_uv_reversed_wrapper:send_sps_pps:1");
                                        if (h264_out_data.sps_pps == null)
                                        {
                                            // only add sps/pps if this NALU does not contain it already
                                            MainActivity.video_buffer_2.put(global_sps_pps_nal_unit_bytes);
                                            data_length = data_length + global_sps_pps_nal_unit_bytes.length;
                                        }
                                        set_bitrate_options();

                                    }

                                    send_sps_pps_every_x_frames_current++;
                                }

                                MainActivity.video_buffer_2.put(h264_out_data.data, 0, h264_out_data.data_len);
                                data_length = data_length + h264_out_data.data_len;

                                // Log.i(TAG,
                                //      "H264:video_frame_age=" + (System.currentTimeMillis() - video_frame_age));

                                send_encoded_video(h264_out_data, data_length);

                                // Log.i(TAG, "toxav_video_send_frame_h264_age:--END--:" + (System.currentTimeMillis() - s_time_send) + "ms");
                            }
                            else
                            {
                                // Log.i(TAG, "video_send_frame_uv_reversed_wrapper:buf_out==null:#" + jj);
                            }

                        }

                        // Log.i(TAG, "toxav_video_send_frame_uv_reversed_wrapper:fetch:--END--:" + (System.currentTimeMillis() - s_time) + "ms");

                    }
                    catch (Exception e)
                    {
                        // e.printStackTrace();
                    }
                }

                /** Part of run(): sends an encoded video packet in a call. */
                private void send_encoded_video(final CallingActivity.h264_encoder_output_data h264_out_data, final long data_length) throws Exception
                {
                    if (Callstate.get().java_video_encoder_delay_set == 0)
                    {
                        Callstate.get().java_video_encoder_delay = (System.currentTimeMillis() -
                                                              Callstate.get().java_video_encoder_delay_start_ts);

                        if ((Callstate.get().java_video_encoder_delay < 3) ||
                            (Callstate.get().java_video_encoder_delay > 300))
                        {
                            Callstate.get().java_video_encoder_delay = 120;
                        }

                        Callstate.get().java_video_encoder_delay_set = 1;
                        //Log.i(TAG,
                        //      "java_video_encoder_delay=" + Callstate.java_video_encoder_delay + " ms");
                    }

                    //Log.i(TAG, "java_video_encoder_delay=" +
                    //           (int) (System.currentTimeMillis() - video_frame_age) + " ms");

                    Callstate.get().delay_add = (int) (System.currentTimeMillis() - h264_out_data.pts);
                    if ((Callstate.get().delay_add < 1) || (Callstate.get().delay_add > 25))
                    {
                        Callstate.get().delay_add = 10;
                    }

                    //Log.i(TAG, "V:AGE:" + Callstate.delay_add + " : " + video_frame_age + " : " +
                    //           ((int) (System.currentTimeMillis() - video_frame_age)));
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "toxav_video_send_frame_uv_reversed_wrapper:new_thread2:calling toxav_video_send_frame_h264_age w=" + frame_width_px + " h=" + frame_height_px + " data_length=" + data_length + " age=" + ((int) (System.currentTimeMillis() - video_frame_age) + Callstate.get().delay_add));
                    }
                    // Log.i(TAG, "toxav_video_send_frame_h264_age:--START--");
                    // long s_time_send = System.currentTimeMillis();
                    send_video_h264_age_to_all_calls(friendnum, frame_width_px,
                            frame_height_px, data_length,
                            (int) (System.currentTimeMillis() - video_frame_age) +
                            Callstate.get().delay_add);
                }

                /** Part of run(): sets the video bitrate options. */
                private void set_bitrate_options() throws Exception
                {
                    send_sps_pps_every_x_frames_current = 0;

                    if (set_vdelay_every_x_frames_current >= set_vdelay_every_x_frames)
                    {
                        set_vdelay_every_x_frames_current = 0;

                        video_frame_age_values[video_frame_age_values_cur_index] = (int) (
                                System.currentTimeMillis() - video_frame_age);
                        video_frame_age_values_cur_index++;
                        if (video_frame_age_values_cur_index >=
                            video_frame_age_values_cur_index_count)
                        {
                            video_frame_age_values_cur_index = 0;
                        }

                        video_frame_age_mean = 0;
                        for (int kk = 0; kk < video_frame_age_values_cur_index_count; kk++)
                        {
                            video_frame_age_mean =
                                    video_frame_age_mean + video_frame_age_values[kk];
                        }

                        video_frame_age_mean = video_frame_age_mean / 10;

                        if (1 == 1)
                        {
                            toxav_option_set(friendnum,
                                             TOXAV_CLIENT_VIDEO_CAPTURE_DELAY_MS.value,
                                             video_frame_age_mean + Callstate.get().delay_add);
                        }
                        else
                        {
                            toxav_option_set(friendnum,
                                             TOXAV_CLIENT_VIDEO_CAPTURE_DELAY_MS.value,
                                             Callstate.get().java_video_encoder_delay);
                        }
                    }

                    set_vdelay_every_x_frames_current++;
                }
            };
            new_thread2.start();

            try
            {
                new_thread.join();
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            if (1 == 1)
            {
                try
                {
                    new_thread2.join();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }

            // Log.i(TAG, "toxav_video_send_frame_uv_reversed_wrapper:all:--END--:" + (System.currentTimeMillis() - s_time_a) + "ms");

            return 0;
        }
        else
        {
            return send_video_uv_reversed_to_all_calls(friendnum, frame_width_px, frame_height_px);
        }
    }

    // FIX: Added outputPaddedWidth parameter for H264 encoder stride alignment (64-byte boundary).
    // Output Y and UV rows are written with outputPaddedWidth stride, padding bytes zeroed.
    // A3: the heavy conversion now runs in native code (NEON on ARM). The original Java
    // implementation is kept as a fallback so functionality is never broken if the native
    // call is unavailable.
    public static byte[] YV12totoNV12(byte[] input, byte[] output, int width, int height,
                                      int yStride, int uStride, int vStride, int outputPaddedWidth)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "YV12totoNV12:width=" + width + " height=" + height + " yStride=" + yStride + " uStride=" + uStride + " vStride=" + vStride + " outputPaddedWidth=" + outputPaddedWidth + " input.length=" + (input != null ? input.length : 0) + " output.length=" + (output != null ? output.length : 0));
        }
        try
        {
            MainActivity.yv12ToNV12_native(input, output, width, height, yStride, uStride, vStride, outputPaddedWidth);
            return output;
        }
        catch (Throwable t)
        {
            return YV12totoNV12_java(input, output, width, height, yStride, uStride, vStride, outputPaddedWidth);
        }
    }

    // Original Java fallback for YV12totoNV12 (used only if the native call fails).
    private static byte[] YV12totoNV12_java(byte[] input, byte[] output, int width, int height,
                                            int yStride, int uStride, int vStride, int outputPaddedWidth)
    {
        final int halfW = width / 2;
        final int halfH = height / 2;
        final int yInSize = yStride * height;
        // FIX: YV12 layout is Y-V-U, so V plane starts at yInSize, U plane starts after V
        final int vInSize = vStride * halfH;
        final int vInStart = yInSize;           // V comes FIRST in YV12
        final int uInStart = yInSize + vInSize; // U comes SECOND in YV12

        // FIX: Copy Y plane row by row with padded output stride, zero padding bytes
        for (int row = 0; row < height; row++)
        {
            System.arraycopy(input, row * yStride, output, row * outputPaddedWidth, width);
            for (int pad = width; pad < outputPaddedWidth; pad++)
            {
                output[row * outputPaddedWidth + pad] = 0;
            }
        }

        // FIX: Interleave U then V into NV12 output with padded UV stride, zero padding bytes
        int outPos = outputPaddedWidth * height;
        int uvPaddedWidth = outputPaddedWidth; // UV row stride matches Y row stride
        for (int row = 0; row < halfH; row++)
        {
            int uRowStart = uInStart + row * uStride;
            int vRowStart = vInStart + row * vStride;
            int rowStartOut = outPos;
            for (int col = 0; col < halfW; col++)
            {
                output[outPos++] = input[uRowStart + col]; // Cb (U) first for NV12
                output[outPos++] = input[vRowStart + col]; // Cr (V) second for NV12
            }
            // Zero padding bytes in UV output row
            int uvRowEnd = rowStartOut + uvPaddedWidth;
            while (outPos < uvRowEnd)
            {
                output[outPos++] = 0;
            }
        }
        return output;
    }

    // FIX: Added outputPaddedWidth parameter for H264 encoder stride alignment (64-byte boundary).
    // Input is stride-padded NV21. Output rows use outputPaddedWidth stride, padding bytes zeroed.
    // Reads interleaved VU from stride-padded input rows, writes interleaved UV contiguously.
    // A3: the heavy conversion now runs in native code (NEON on ARM). The original Java
    // implementation is kept as a fallback so functionality is never broken if the native
    // call is unavailable.
    public static byte[] NV21toNV12(byte[] input, byte[] output, int width, int height, int yStride, int outputPaddedWidth)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "NV21toNV12:width=" + width + " height=" + height + " yStride=" + yStride + " outputPaddedWidth=" + outputPaddedWidth + " input.length=" + (input != null ? input.length : 0) + " output.length=" + (output != null ? output.length : 0));
        }
        try
        {
            MainActivity.nv21ToNV12_native(input, output, width, height, yStride, outputPaddedWidth);
            return output;
        }
        catch (Throwable t)
        {
            return NV21toNV12_java(input, output, width, height, yStride, outputPaddedWidth);
        }
    }

    // Original Java fallback for NV21toNV12 (used only if the native call fails).
    private static byte[] NV21toNV12_java(byte[] input, byte[] output, int width, int height, int yStride, int outputPaddedWidth)
    {
        final int halfW = width / 2;
        final int halfH = height / 2;
        final int yInSize = yStride * height;

        // FIX: Copy Y plane row by row with padded output stride, zero padding bytes
        for (int row = 0; row < height; row++)
        {
            System.arraycopy(input, row * yStride, output, row * outputPaddedWidth, width);
            for (int pad = width; pad < outputPaddedWidth; pad++)
            {
                output[row * outputPaddedWidth + pad] = 0;
            }
        }

        // FIX: Swap VU->UV with padded UV stride, zero padding bytes
        int outPos = outputPaddedWidth * height;
        int uvPaddedWidth = outputPaddedWidth; // UV row stride matches Y row stride
        for (int row = 0; row < halfH; row++)
        {
            int uvRowStart = yInSize + row * yStride; // UV rows use same stride as Y in NV21
            int rowStartOut = outPos;
            for (int col = 0; col < halfW; col++)
            {
                int srcPair = uvRowStart + col * 2;
                output[outPos++] = input[srcPair + 1]; // Cb (U) - was at odd position in NV21
                output[outPos++] = input[srcPair];     // Cr (V) - was at even position in NV21
            }
            // Zero padding bytes in UV output row
            int uvRowEnd = rowStartOut + uvPaddedWidth;
            while (outPos < uvRowEnd)
            {
                output[outPos++] = 0;
            }
        }
        return output;
    }

    // FLOW av-video | out | wrap | camera frame -> native toxav_video_send_frame
    static int toxav_video_send_frame_wrapper(byte[] buf, long friendnum, int frame_width_px, int frame_height_px, long capture_ts)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "toxav_video_send_frame_wrapper:buf.length=" + (buf != null ? buf.length : 0) + " frame_width_px=" + frame_width_px + " frame_height_px=" + frame_height_px + " capture_ts=" + capture_ts);
        }
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) && (MainActivity.PREF__use_H264_hw_encoding) &&
            HelperCall.outgoing_uses_h264())
        {
            feed_h264_encoder(buf, frame_width_px, frame_height_px, capture_ts);

            for (int jj = 0; jj < 2; jj++)
            {
                CallingActivity.h264_encoder_output_data h264_out_data = fetch_from_h264_encoder();
                byte[] buf_out = h264_out_data.data;

                if (h264_out_data.sps_pps != null)
                {
                    save_sps_pps_nal(h264_out_data.sps_pps, h264_out_data.data_len);
                }

                if (buf_out != null)
                {
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "toxav_video_send_frame_wrapper:jj=" + jj + " buf_out.length=" + buf_out.length + " h264_out_data.data_len=" + h264_out_data.data_len);
                    }
                    if (global_sps_pps_nal_unit_bytes != null)
                    {
                        if (send_sps_pps_every_x_frames_current > send_sps_pps_every_x_frames)
                        {
                            // Log.i(TAG, "video_send_frame_uv_reversed_wrapper:send_sps_pps:2");
                            MainActivity.video_buffer_2.rewind();
                            MainActivity.video_buffer_2.put(global_sps_pps_nal_unit_bytes);
                            send_video_h264_to_all_calls(friendnum, frame_width_px, frame_height_px,
                                                         global_sps_pps_nal_unit_bytes.length);
                            send_sps_pps_every_x_frames_current = 0;
                        }

                        send_sps_pps_every_x_frames_current++;
                    }

                    MainActivity.video_buffer_2.rewind();
                    MainActivity.video_buffer_2.put(buf_out, 0, h264_out_data.data_len);
                    send_video_h264_to_all_calls(friendnum, frame_width_px, frame_height_px,
                                                 h264_out_data.data_len);
                }
                else
                {
                    // Log.i(TAG, "toxav_video_send_frame_wrapper:buf_out==null");
                }
            }

            return 0;
        }
        else
        {
            return send_video_to_all_calls(friendnum, frame_width_px, frame_height_px);
        }
    }
}
