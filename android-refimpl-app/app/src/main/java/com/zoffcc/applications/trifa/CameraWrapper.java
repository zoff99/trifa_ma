/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2017 Zoff <zoff@zoff.cc>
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

import android.graphics.ImageFormat;
import android.hardware.Camera;
import android.os.AsyncTask;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import android.view.SurfaceHolder;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;

import static com.zoffcc.applications.trifa.CallingActivity.device_orientation;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperGeneric.update_fps;
import static com.zoffcc.applications.trifa.MainActivity.PREF__UV_reversed;
import static com.zoffcc.applications.trifa.MainActivity.PREF__cam_recording_hint;
import static com.zoffcc.applications.trifa.MainActivity.PREF__camera_get_preview_format;
import static com.zoffcc.applications.trifa.MainActivity.PREF__fps_half;
import static com.zoffcc.applications.trifa.MainActivity.PREF__set_fps;
import static com.zoffcc.applications.trifa.MainActivity.PREF__video_cam_resolution;
import static com.zoffcc.applications.trifa.MainActivity.yv12Rotate180_native;
import static com.zoffcc.applications.trifa.MainActivity.yv12Rotate270_native;
import static com.zoffcc.applications.trifa.MainActivity.yv12Rotate90_native;
import static com.zoffcc.applications.trifa.TRIFAGlobals.CAMPREVIEW_NUM_BUFFERS;
import static com.zoffcc.applications.trifa.TRIFAGlobals.DEBUG_VIDEO_CAPTURE_TAG;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_FRAME_RATE_OUTGOING;
import static com.zoffcc.applications.trifa.TRIFAGlobals.count_video_frame_sent;
import static com.zoffcc.applications.trifa.TRIFAGlobals.last_video_frame_sent;

public class CameraWrapper
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int CAM_RETRY_MS = 200;
    private static final int ROT_90 = 90;
    private static final int ROT_180 = 180;
    private static final int ROT_270 = 270;
    private static final int FULL_TURN = 360;
    private static final int PREVIEW_FPS_X1000 = 15000;
    private static final int W_VGA = 640;
    private static final int H_VGA = 480;
    private static final int W_FHD = 1920;
    private static final int H_FHD = 1080;
    private static final int W_HD = 1280;
    private static final int H_HD = 720;
    private static final float BITS_PER_BYTE_F = 8.0f;
    private static final int FPS_CALC_FRAMES = 20;
    private static final int FPS_CALC_MS = 2000;
    private static final float MS_PER_SEC_F = 1000.0f;
    private static final double ROUND_HALF = 0.5;
    private static final int YUV_UV_DIV = 4;

    private static final String TAG = "CameraWrapper";
    static Camera mCamera;
    static Camera.CameraInfo cameraInfo = null;
    private static CameraWrapper mCameraWrapper;
    static int camera_video_rotate_angle = 0;
    private boolean mIsPreviewing = false;
    static byte[] data_new = null;
    private CameraPreviewCallback mCameraPreviewCallback;
    // private byte[] mImageCallbackBuffer = new byte[(CameraWrapper.IMAGE_WIDTH * CameraWrapper.IMAGE_HEIGHT) + ((CameraWrapper.IMAGE_WIDTH / 2) * (CameraWrapper.IMAGE_HEIGHT / 2)) + ((CameraWrapper.IMAGE_WIDTH / 2) * (CameraWrapper.IMAGE_HEIGHT / 2))];
    static Camera.Size camera_preview_size2 = null;
    // FIX: Store actual hardware strides independently per plane
    static int camera_y_stride = 0;
    static int camera_u_stride = 0;
    static int camera_v_stride = 0;
    int video_send_res = 0;
    boolean use_frame = true;
    static long camera_preview_call_back_ts_first_frame = -1;
    static long camera_preview_call_back_start_ts = -1;

    public interface CamOpenOverCallback
    {
        public void cameraHasOpened();
    }

    private CameraWrapper()
    {
    }

    public static synchronized CameraWrapper getInstance()
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "getInstance:mCameraWrapper=" + (mCameraWrapper != null));
        }
        if (mCameraWrapper == null)
        {
            mCameraWrapper = new CameraWrapper();
        }

        return mCameraWrapper;
    }

    public void doOpenCamera(CamOpenOverCallback callback, boolean front_camera)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doOpenCamera:front_camera=" + front_camera);
        }
        doOpenCamera_wrapper(callback, front_camera);
    }

    public void doOpenCamera_wrapper(CamOpenOverCallback callback, boolean front_camera)
    {
        open_camera_by_facing(front_camera);

        if (mCamera == null)
        {
            // some devices only have a front camera, or only a back camera
            Log.i(TAG, "doOpenCamera_wrapper:front_camera=" + front_camera + " not possible, trying the other side");
            open_camera_by_facing(!front_camera);
        }

        if (mCamera == null)
        {
            throw new RuntimeException("doOpenCamera_wrapper:Unable to open camera");
        }

        // remember the camera that is really open, not the one that was wanted
        final boolean front_is_open = (cameraInfo.facing == Camera.CameraInfo.CAMERA_FACING_FRONT);
        CallingActivity.active_camera_type = front_is_open ? CallingActivity.FRONT_CAMERA_USED : CallingActivity.BACK_CAMERA_USED;

        Log.i(TAG, "doOpenCamera_wrapper:Camera open finished");
        callback.cameraHasOpened();
    }

    /** false: there is nothing to switch to. Some devices have only 1 camera, or none. */
    static boolean has_front_and_back_camera()
    {
        boolean has_front = false;
        boolean has_back = false;
        try
        {
            final int num_cameras = Camera.getNumberOfCameras();
            for (int i = 0; i < num_cameras; i++)
            {
                final Camera.CameraInfo info = new Camera.CameraInfo();
                Camera.getCameraInfo(i, info);
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT)
                {
                    has_front = true;
                }
                else
                {
                    has_back = true;
                }
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "has_front_and_back_camera:EE:" + e.getMessage());
        }
        return (has_front) && (has_back);
    }

    /** Part of doOpenCamera_wrapper(): opens the front or back camera. */
    private void open_camera_by_facing(final boolean front_camera)
    {
        try
        {
            if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
            {
                Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doOpenCamera_wrapper:front_camera=" + front_camera + " numCameras=" + Camera.getNumberOfCameras());
            }
            Log.i(TAG, "doOpenCamera_wrapper:Camera open....");
            int numCameras = Camera.getNumberOfCameras();
            int camera_type = Camera.CameraInfo.CAMERA_FACING_FRONT;

            if (front_camera == false)
            {
                camera_type = Camera.CameraInfo.CAMERA_FACING_BACK;
            }

            cameraInfo = new Camera.CameraInfo();
            Log.i(TAG, "doOpenCamera_wrapper:numCameras=" + numCameras);

            for (int i = 0; i < numCameras; i++)
            {
                Log.i(TAG, "doOpenCamera_wrapper:check camera num " + i);
                Camera.getCameraInfo(i, cameraInfo);

                if (!(cameraInfo.facing == camera_type))
                {
                    continue;
                }
                try
                {
                    Log.i(TAG, "doOpenCamera_wrapper:Camera.open " + i);
                    mCamera = Camera.open(i);
                    Log.i(TAG, "doOpenCamera_wrapper:Camera.open " + i + " done:" + mCamera);
                }
                catch (Exception e)
                {
                    Log.i(TAG, "doOpenCamera_wrapper:check camera num " + i + " EE1:" + e.getMessage());

                    e.printStackTrace();

                    try
                    {
                        Thread.sleep(CAM_RETRY_MS);
                    }
                    catch (InterruptedException e1)
                    {
                        // e1.printStackTrace();
                    }

                    try
                    {
                        mCamera = Camera.open(i);
                    }
                    catch (Exception e2)
                    {
                        e2.printStackTrace();
                        mCamera = null;
                    }
                }

                break;

            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public void doStartPreview(SurfaceHolder holder, float previewRate)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doStartPreview:mIsPreviewing=" + mIsPreviewing);
        }
        Log.i(TAG, "doStartPreview...");

        if (mIsPreviewing)
        {
            Log.i(TAG, "doStartPreview:stopPreview");
            mCamera.stopPreview();
            return;
        }

        try
        {
            Log.i(TAG, "doStartPreview:setPreviewDisplay");
            mCamera.setPreviewDisplay(holder);
        }
        catch (IOException e)
        {
            Log.i(TAG, "doStartPreview:EE:" + e.getMessage());
            e.printStackTrace();
        }
        catch (Exception e)
        {
            Log.i(TAG, "doStartPreview:EE2:" + e.getMessage());
            e.printStackTrace();
        }

        Log.i(TAG, "doStartPreview:initCamera");
        initCamera();
    }


    public void doStopCamera()
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doStopCamera:mCamera=" + (mCamera != null));
        }
        Log.i(TAG, "doStopCamera");

        if (mCamera != null)
        {
            mCameraPreviewCallback.close();
            mCamera.setPreviewCallback(null);
            mCamera.stopPreview();
            this.mIsPreviewing = false;
            mCamera.setPreviewCallback(null);
            mCamera.release();
            mCameraPreviewCallback.reset();
            mCamera = null;
        }
    }

    static int getRotation()
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "getRotation:device_orientation=" + device_orientation + " facing=" + (cameraInfo != null ? cameraInfo.facing : -1));
        }
        Log.i(TAG, "[sum]================");
        Display display = CallingActivity.ca.getWindowManager().getDefaultDisplay();
        int rotation = display.getRotation();
        int degrees = 0;
        int result = 0;

        switch (rotation)
        {
            case Surface.ROTATION_0:
                degrees = 0;
                break;

            case Surface.ROTATION_90:
                degrees = ROT_90;
                break;

            case Surface.ROTATION_180:
                degrees = ROT_180;
                break;

            case Surface.ROTATION_270:
                degrees = ROT_270;
                break;
        }

        Log.i(TAG, "cam:getRotation:[display]degrees:1:=" + degrees);

        // now compensate for device orientation
        if (device_orientation == ROT_90)
        {
            degrees = degrees + ROT_270;
        }
        else if (device_orientation == ROT_270)
        {
            degrees = degrees + ROT_90;
        }
        else if (device_orientation == ROT_180)
        {
            degrees = degrees + ROT_180;
        }

        Log.i(TAG, "cam:getRotation:[display]degrees:2:=" + degrees);

        if (cameraInfo.facing == Camera.CameraInfo.CAMERA_FACING_FRONT)
        {
            result = (cameraInfo.orientation + degrees) % FULL_TURN;
            Log.i(TAG,
                  "cam:getRotation:[FRONT CAMERA] tmp=" + (cameraInfo.orientation + degrees) + " result=" + result);
            // result = (360 - result) % 360;    // compensate the mirror
        }
        else
        {
            result = (cameraInfo.orientation - degrees + FULL_TURN) % FULL_TURN;
        }


        Log.i(TAG, "cam:getRotation:[camera]cameraInfo.orientation=" + cameraInfo.orientation);
        Log.i(TAG, "cam:getRotation:[display]degrees=" + degrees);
        Log.i(TAG, "cam:getRotation:[sum]result=" + result);
        Log.i(TAG, "cam:getRotation:[sum]================");
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "getRotation:result=" + result);
        }
        return result;
    }

    private void initCamera()
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "initCamera:mCamera=" + (mCamera != null));
        }
        Log.i(TAG, "initCamera:camera:startPreview:initCamera:start");

        configureCameraParameters();
    }

    private void configureCameraParameters()
    {
        if (mCamera != null)
        {
            log_camera_capabilities();

            Camera.Parameters mCameraParamters = mCamera.getParameters();
            set_preview_format_and_flash(mCameraParamters);

            set_preview_frame_rate(mCameraParamters);

            set_preview_resolution(mCameraParamters);
            // ------ use buffer ------

            // mCamera.setParameters(mCameraParamters);

            try
            {
                Log.i(TAG, "initCamera:camera:startPreview:001");
                mCamera.startPreview();
                Log.i(TAG, "initCamera:camera:startPreview:002");
            }
            catch (Exception pe)
            {
                pe.printStackTrace();
                Log.i(TAG, "initCamera:camera:startPreview:EE:" + pe.getMessage());
            }

            this.mIsPreviewing = true;
        }
        else
        {
            Log.i(TAG, "initCamera:camera:startPreview:mCamera==NULL");
        }
    }

    /** Part of configureCameraParameters(): logs rotation and the supported preview sizes and formats. */
    private void log_camera_capabilities()
    {
        try
        {
            camera_video_rotate_angle = getRotation();
            Log.i(TAG, "initCamera:camera_video_rotate_angle=" + camera_video_rotate_angle);
            // TODO: ------ DEBUG --------
            // TODO: ------ DEBUG --------
            // TODO: ------ DEBUG --------
            // TODO: ------ DEBUG --------
            // TODO: ------ DEBUG --------
            // TODO: ------ DEBUG --------
            // camera_video_rotate_angle = 0;
            // TODO: ------ DEBUG --------
            // TODO: ------ DEBUG --------
            // TODO: ------ DEBUG --------
            // TODO: ------ DEBUG --------
            // TODO: ------ DEBUG --------
            // TODO: ------ DEBUG --------
            CameraSurfacePreview.mSupportedPreviewSizes = mCamera.getParameters().getSupportedPreviewSizes();

            try
            {
                int j;

                for (j = 0; j < CameraSurfacePreview.mSupportedPreviewSizes.size(); j++)
                {
                    Log.i(TAG, "initCamera:SupportedPreviewSizes=" +
                               CameraSurfacePreview.mSupportedPreviewSizes.get(j).width + "x" +
                               CameraSurfacePreview.mSupportedPreviewSizes.get(j).height);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            List<Integer> pfs = mCamera.getParameters().getSupportedPreviewFormats();

            try
            {
                int j;

                for (j = 0; j < pfs.size(); j++)
                {
                    Log.i(TAG, "initCamera:SupportedPreviewFormats=" + pfs.get(j));
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
                Log.i(TAG, "initCamera:camera:startPreview:EEE:" + e.getMessage());
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of configureCameraParameters(): sets the preview format, flash mode and rotation. */
    private void set_preview_format_and_flash(final Camera.Parameters mCameraParamters)
    {
        try
        {
            List<Integer> camera_preview_formats = mCameraParamters.getSupportedPreviewFormats();
            int selectedCameraPreviewFormat = 0;

            if (PREF__camera_get_preview_format.equals("YV12"))
            {
                for (int i = 0; i < camera_preview_formats.size() && selectedCameraPreviewFormat == 0; i++)
                {
                    int format = camera_preview_formats.get(i);

                    switch (format)
                    {
                        case ImageFormat.YV12: // this is preferred
                            selectedCameraPreviewFormat = format;
                            Log.i(TAG, "initCamera:SupportedPreviewFormats:using Preview format [" + i + "] " + format);
                            break;

                        default:
                            Log.i(TAG, "initCamera:SupportedPreviewFormats:Unsupported Preview format [" + i + "] " +
                                       format);
                            break;
                    }
                }
            }

            if (selectedCameraPreviewFormat == 0)
            {
                // if YV12 is not supported then try NV21
                for (int i = 0; i < camera_preview_formats.size() && selectedCameraPreviewFormat == 0; i++)
                {
                    int format = camera_preview_formats.get(i);

                    switch (format)
                    {
                        case ImageFormat.NV21:
                            selectedCameraPreviewFormat = format;
                            Log.i(TAG,
                                  "initCamera:SupportedPreviewFormats:2:using Preview format [" + i + "] " + format);
                            break;

                        default:
                            Log.i(TAG, "initCamera:SupportedPreviewFormats:2:Unsupported Preview format [" + i + "] " +
                                       format);
                            break;
                    }
                }
            }

            if (selectedCameraPreviewFormat == 0)
            {
                mCameraParamters.setPreviewFormat(ImageFormat.YV12); // order here is Y-V-U !!
                Log.i(TAG, "initCamera:SupportedPreviewFormats:set default format YV12");
            }
            else
            {
                mCameraParamters.setPreviewFormat(selectedCameraPreviewFormat);
            }

            mCameraParamters.setFlashMode("off");
            mCameraParamters.setRotation(0);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of configureCameraParameters(): sets the preview frame rate range and recording hints. */
    private void set_preview_frame_rate(final Camera.Parameters mCameraParamters)
    {
        try
        {
            try
            {
                List<Integer> preview_framerates = mCameraParamters.getSupportedPreviewFrameRates();
                Log.i(TAG, "initCamera:preview_framerates=" + preview_framerates);
                List<int[]> preview_framerates2 = mCameraParamters.getSupportedPreviewFpsRange();
                int i;
                int j;

                for (i = 0; i < preview_framerates2.size(); i++)
                {
                    Log.i(TAG, "initCamera:preview_framerates2[" + i + "]=" + preview_framerates2.get(i).length);

                    for (j = 0; j < preview_framerates2.get(i).length; j++)
                    {
                        Log.i(TAG,
                              "initCamera:preview_framerates2[" + i + "," + j + "]=" + preview_framerates2.get(i)[j]);
                    }
                }

                // HINT: this crashes some devices
                if (PREF__set_fps)
                {
                    Log.i(TAG, "initCamera:preview_framerates2:SET:setting FPS to 15:START");
                    mCameraParamters.setPreviewFpsRange(PREVIEW_FPS_X1000, PREVIEW_FPS_X1000);
                    Log.i(TAG, "initCamera:preview_framerates2:SET:setting FPS to 15:Ready");
                }
                else
                {
                    Log.i(TAG, "initCamera:preview_framerates2:SET:not setting FPS");
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            if (PREF__cam_recording_hint)
            {
                mCameraParamters.setRecordingHint(true);
            }

            mCameraParamters.setWhiteBalance(Camera.Parameters.WHITE_BALANCE_AUTO);
            mCameraParamters.setSceneMode(Camera.Parameters.SCENE_MODE_AUTO);
            Log.i(TAG, "initCamera:preview size before=" + mCameraParamters.getPreviewSize().width + "," +
                       mCameraParamters.getPreviewSize().height);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of configureCameraParameters(): sets the preview resolution for video calls. */
    private void set_preview_resolution(final Camera.Parameters mCameraParamters)
    {
        try
        {
            // ---------- configure camera resolution for video calling ------------
            int IMAGE_WIDTH = W_VGA;
            int IMAGE_HEIGHT = H_VGA;

            if (PREF__video_cam_resolution == 2)
            {
                IMAGE_WIDTH = W_FHD;
                IMAGE_HEIGHT = H_FHD;
            }
            else if (PREF__video_cam_resolution == 1)
            {
                IMAGE_WIDTH = W_HD;
                IMAGE_HEIGHT = H_HD;
            }
            else
            {
                // default setting
                IMAGE_WIDTH = W_VGA;
                IMAGE_HEIGHT = H_VGA;
            }
            // ---------- configure camera resolution for video calling ------------

            mCameraParamters.setPreviewSize(IMAGE_WIDTH, IMAGE_HEIGHT);
            Log.i(TAG, "initCamera:preview size after 1=" + mCameraParamters.getPreviewSize().width + "," +
                       mCameraParamters.getPreviewSize().height);
            mCamera.setDisplayOrientation(ROT_90); // always 90 ??
            // After the 90 deg rotation the portrait preview is HEIGHT x WIDTH.
            CameraSurfacePreview.setPreviewAspectRatio(IMAGE_HEIGHT, IMAGE_WIDTH);
            Log.i(TAG, "initCamera:preview size after 2=" + mCameraParamters.getPreviewSize().width + "," +
                       mCameraParamters.getPreviewSize().height);

            List<String> focusModes = mCameraParamters.getSupportedFocusModes();
            if (focusModes.contains(android.hardware.Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO))
            {
                mCameraParamters.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
            }

            mCameraPreviewCallback = new CameraPreviewCallback();
            // ------ use buffer ------
            mCamera.setParameters(mCameraParamters);
            Camera.Parameters mCameraParamters2 = mCamera.getParameters();
            int previewFormat = mCameraParamters2.getPreviewFormat();
            int bitsperpixel = ImageFormat.getBitsPerPixel(previewFormat);
            float byteperpixel = (float) bitsperpixel / BITS_PER_BYTE_F;
            int frame_bytesize = (int) (((float) mCameraParamters.getPreviewSize().width *
                                         (float) mCameraParamters.getPreviewSize().height) * byteperpixel);
            Log.i(TAG,
                  "initCamera:bitsperpixel=" + bitsperpixel + " byteperpixel=" + byteperpixel + " frame_bytesize=" +
                  frame_bytesize);
            Log.i(TAG, "initCamera:previewFormat=" + previewFormat + " camerasize.w=" +
                       mCameraParamters.getPreviewSize().width + " camerasize.h=" +
                       mCameraParamters.getPreviewSize().height);
            Log.i(TAG, "initCamera:previewFormats:ImageFormat.YV12=" + ImageFormat.YV12);
            Log.i(TAG, "initCamera:previewFormats:ImageFormat.NV21=" + ImageFormat.NV21);
            Log.i(TAG, "initCamera:previewFormats:ImageFormat.YUY2=" + ImageFormat.YUY2);
            mCamera.setPreviewCallbackWithBuffer(
                    mCameraPreviewCallback);    // assign the callback called when a frame is shown by the camera preview (for frame processing)
            // **broken ** // setupCallback((3 * s.width * s.height / 2));
            setupCallback(frame_bytesize);
            // mCamera.addCallbackBuffer(new byte[3 * s.width * s.height / 2]);  // create a reusable buffer for the data passed to onPreviewFrame call (in order to avoid GC)
            mCameraPreviewCallback.reset();
            Log.i(TAG, "initCamera:previewFormats:999");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // A4: On the hardware H264 path the raw frame copy into video_buffer_2 is
    // unused (that buffer is overwritten with the encoded H264 data before it is
    // sent), so we skip the copy there. On the VP8 path the raw copy IS required
    // because JNI reads video_buffer_2 directly. This mirrors the exact condition
    // used by the send wrappers in HelperGeneric.
    private static boolean is_h264_hw_encode_path()
    {
        return (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP)
               && MainActivity.PREF__use_H264_hw_encoding
               && HelperCall.outgoing_uses_h264();
    }

    private void setupCallback(int bufferSize)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "setupCallback:bufferSize=" + bufferSize + " CAMPREVIEW_NUM_BUFFERS=" + CAMPREVIEW_NUM_BUFFERS);
        }
        for (int i = 0; i < CAMPREVIEW_NUM_BUFFERS; ++i)
        {
            byte[] cameraBuffer = new byte[bufferSize];
            mCamera.addCallbackBuffer(cameraBuffer);
        }
    }

    private class proccesImageOnBackground extends AsyncTask<Void, Void, Void>
    {
        private byte[] data;
        public int[] procImage;
        private int num = -1;
        CameraPreviewCallback cb;
        long capture_ts;
        long s_time;

        proccesImageOnBackground(final byte[] _data, CameraPreviewCallback _cb)
        {
            if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
            {
                Log.i(DEBUG_VIDEO_CAPTURE_TAG, "proccesImageOnBackground:data.length=" + (_data != null ? _data.length : 0));
            }
            // Log.i(TAG, "proccesImageOnBackground:--START--");
            // s_time = System.currentTimeMillis();

            data = _data;
            cb = _cb;
            // num = (int) ((Math.random() * 10000f));
            capture_ts = System.currentTimeMillis();
        }

        @Override
        protected Void doInBackground(Void... voids)
        {
            if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
            {
                Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doInBackground:my_video_enabled=" + Callstate.get().my_video_enabled + " tox_call_state=" + Callstate.get().tox_call_state + " rotate_angle=" + CameraWrapper.camera_video_rotate_angle + " format=" + PREF__camera_get_preview_format + " data.length=" + (data != null ? data.length : 0));
            }

            // Log.i(TAG, "doInBackground:start:#" + num);
            processCameraFrame();

            // Log.i(TAG, "doInBackground:END:#" + num);

            // Log.i(TAG, "proccesImageOnBackground:--END--:" + (System.currentTimeMillis() - s_time) + "ms");

            return null;
        }

        private void processCameraFrame()
        {
            try
            {
                // Log.i(TAG, "Callstate.tox_call_state=" + Callstate.tox_call_state + " my_video_enabled=" + Callstate.my_video_enabled);
                // The camera is shared by both calls, so ask all slots and
                // not only slot 0: a ringing or already ended call in slot 0
                // must not stop the camera for a call that is running.
                processOutgoingVideoFrame();
            }
            catch (java.nio.BufferOverflowException e)
            {
                e.printStackTrace();
                Log.i(TAG, "onPreviewFrame:EE1:" + e.getMessage());
            }
            catch (Exception e)
            {
                e.printStackTrace();
                Log.i(TAG, "onPreviewFrame:EE2:" + e.getMessage());
            }
        }

        private void processOutgoingVideoFrame()
        {
            if (HelperCall.outgoing_video_wanted())
                {
                sendOutgoingVideoFrame();
            }
        }

        // ---- extracted from processOutgoingVideoFrame (then branch) ----
        private void sendOutgoingVideoFrame()
        {
            // only send video frame if a call has started
            if (HelperCall.outgoing_video_active())
            {
                if ((PREF__fps_half) && (!use_frame))
                {
                    use_frame = true;
                }
                else
                {
                    // FIX: Retrieve stored independent strides for all rotation calls
                    int ys = camera_y_stride;
                    int us = camera_u_stride;
                    int vs = camera_v_stride;

                    if (CameraWrapper.camera_video_rotate_angle == ROT_90)
                    {
                        rotate_frame_90(ys, us, vs);
                        send_frame_rotated_90();

                    }
                    else if (CameraWrapper.camera_video_rotate_angle == ROT_270)
                    {

                        rotate_frame_270(ys, us, vs);
                        send_frame_rotated_270();
                    }
                    else if (CameraWrapper.camera_video_rotate_angle == ROT_180)
                    {
                        rotate_frame_180(ys, us, vs);
                        send_frame_rotated_180();
                    }
                    else
                    {
                        copy_raw_frame();
                        if (PREF__UV_reversed)
                        {
                            video_send_res = CallVideoSend.toxav_video_send_frame_uv_reversed_wrapper(data,
                                                                                                      tox_friend_by_public_key__wrapper(
                                                                                                              Callstate.get().friend_pubkey),
                                                                                                      camera_preview_size2.width,
                                                                                                      camera_preview_size2.height,
                                                                                                      capture_ts);

                            if (video_send_res != 0)
                            {
                                Log.i(TAG, "video:008:res=" + video_send_res + ":" +
                                           ToxVars.TOXAV_ERR_SEND_FRAME.value_str(video_send_res));
                            }
                        }
                        else
                        {
                            CallVideoSend.toxav_video_send_frame_wrapper(data,
                                                                         tox_friend_by_public_key__wrapper(
                                                                                 Callstate.get().friend_pubkey),
                                                                         camera_preview_size2.width,
                                                                         camera_preview_size2.height,
                                                                         capture_ts);
                        }
                    }

                    update_outgoing_fps();
                }
            }
            else
            {
                // Log.i(TAG, "onPreviewFrame:not sending video:Callstate.tox_call_state=" + Callstate.tox_call_state);
            }
        }

        /** Part of sendOutgoingVideoFrame(): counts the outgoing video frames per second. */
        private void update_outgoing_fps()
        {
            try
            {
                if (last_video_frame_sent == -1)
                {
                    last_video_frame_sent = System.currentTimeMillis();
                    count_video_frame_sent++;
                }
                else
                {
                    if ((count_video_frame_sent > FPS_CALC_FRAMES) ||
                        ((last_video_frame_sent + FPS_CALC_MS) < System.currentTimeMillis()))
                    {
                        VIDEO_FRAME_RATE_OUTGOING = (int) ((((float) count_video_frame_sent / ((float) (
                                (System.currentTimeMillis() - last_video_frame_sent) / MS_PER_SEC_F))) / 1.0f) +
                                                           ROUND_HALF);
                        // Log.i(TAG, "VIDEO_FRAME_RATE_OUTGOING=" + VIDEO_FRAME_RATE_OUTGOING + " fps");
                        update_fps();
                        last_video_frame_sent = System.currentTimeMillis();
                        count_video_frame_sent = -1;
                    }

                    count_video_frame_sent++;
                }

                use_frame = false;
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        /** Part of sendOutgoingVideoFrame(): rotates the camera frame by 180 degrees. */
        private void rotate_frame_180(final int ys, final int us, final int vs)
        {
            try
            {
                if (PREF__camera_get_preview_format.equals("YV12"))
                {
                    if (data_new == null)
                    {
                        data_new = new byte[data.length];
                    }
                    else if (data_new.length < data.length)
                    {
                        data_new = new byte[data.length];
                    }
                    // FIX: Pass independent strides to native rotation
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doInBackground:calling YV12rotate180 w=" + camera_preview_size2.width + " h=" + camera_preview_size2.height + " ys=" + ys + " us=" + us + " vs=" + vs);
                    }
                    data_new = YV12rotate180(data, data_new, camera_preview_size2.width,
                                             camera_preview_size2.height, ys, us, vs);
                }
                else
                {
                    if (data_new == null)
                    {
                        data_new = new byte[data.length];
                    }
                    else if (data_new.length < data.length)
                    {
                        data_new = new byte[data.length];
                    }
                    // FIX: Pass yStride to NV21 rotation
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doInBackground:calling NV21rotate180 w=" + camera_preview_size2.width + " h=" + camera_preview_size2.height + " ys=" + ys);
                    }
                    data_new = NV21rotate180(data, data_new, camera_preview_size2.width,
                                             camera_preview_size2.height, ys);
                }


                // A4: skip the raw copy on the H264 HW path (unused there).
                if (!is_h264_hw_encode_path())
                {
                    MainActivity.video_buffer_2.rewind();
                    MainActivity.video_buffer_2.put(data_new);
                }

                // -------------------------------------------------
                // android has the order YVU (instead of YUV) !!
                // so we need to call ..._uv_reversed here
                // -------------------------------------------------
                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doInBackground:calling toxav_video_send_frame_uv_reversed_wrapper w=" + camera_preview_size2.width + " h=" + camera_preview_size2.height);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        /** Part of sendOutgoingVideoFrame(): sends the frame rotated by 180 degrees. */
        private void send_frame_rotated_180()
        {
            try
            {
                if (PREF__UV_reversed)
                {
                    video_send_res = CallVideoSend.toxav_video_send_frame_uv_reversed_wrapper(data_new,
                                                                                              tox_friend_by_public_key__wrapper(
                                                                                                      Callstate.get().friend_pubkey),
                                                                                              camera_preview_size2.width,
                                                                                              camera_preview_size2.height,
                                                                                              capture_ts);

                    if (video_send_res != 0)
                    {
                        Log.i(TAG, "video:007:res=" + video_send_res + ":" +
                                   ToxVars.TOXAV_ERR_SEND_FRAME.value_str(video_send_res));
                    }
                }
                else
                {
                    CallVideoSend.toxav_video_send_frame_wrapper(data_new,
                                                                 tox_friend_by_public_key__wrapper(
                                                                         Callstate.get().friend_pubkey),
                                                                 camera_preview_size2.width,
                                                                 camera_preview_size2.height,
                                                                 capture_ts);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        /** Part of sendOutgoingVideoFrame(): rotates the camera frame by 90 degrees. */
        private void rotate_frame_90(final int ys, final int us, final int vs)
        {
            try
            {
                if (PREF__camera_get_preview_format.equals("YV12"))
                {
                    if (data_new == null)
                    {
                        data_new = new byte[data.length];
                    }
                    else if (data_new.length < data.length)
                    {
                        data_new = new byte[data.length];
                    }
                    // FIX: Pass independent strides to native rotation
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doInBackground:calling YV12rotate90 w=" + camera_preview_size2.width + " h=" + camera_preview_size2.height + " ys=" + ys + " us=" + us + " vs=" + vs);
                    }
                    data_new = YV12rotate90(data, data_new, camera_preview_size2.width,
                                            camera_preview_size2.height, ys, us, vs);
                }
                else
                {
                    if (data_new == null)
                    {
                        data_new = new byte[data.length];
                    }
                    else if (data_new.length < data.length)
                    {
                        data_new = new byte[data.length];
                    }
                    // FIX: Pass yStride to NV21 rotation
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doInBackground:calling NV21rotate90 w=" + camera_preview_size2.width + " h=" + camera_preview_size2.height + " ys=" + ys);
                    }
                    data_new = NV21rotate90(data, data_new, camera_preview_size2.width,
                                            camera_preview_size2.height, ys);
                }

                // A4: skip the raw copy on the H264 HW path (unused there).
                if (!is_h264_hw_encode_path())
                {
                    MainActivity.video_buffer_2.rewind();
                    MainActivity.video_buffer_2.put(data_new);
                }

                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doInBackground:calling toxav_video_send_frame_uv_reversed_wrapper w=" + camera_preview_size2.height + " h=" + camera_preview_size2.width);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        /** Part of sendOutgoingVideoFrame(): sends the frame rotated by 90 degrees. */
        private void send_frame_rotated_90()
        {
            try
            {
                if (PREF__UV_reversed)
                {
                    video_send_res = CallVideoSend.toxav_video_send_frame_uv_reversed_wrapper(data_new,
                                                                                              tox_friend_by_public_key__wrapper(
                                                                                                      Callstate.get().friend_pubkey),
                                                                                              camera_preview_size2.height,
                                                                                              camera_preview_size2.width,
                                                                                              capture_ts);

                    if (video_send_res != 0)
                    {
                        Log.i(TAG, "video:004:res=" + video_send_res + ":" +
                                   ToxVars.TOXAV_ERR_SEND_FRAME.value_str(video_send_res));
                    }
                }
                else
                {
                    CallVideoSend.toxav_video_send_frame_wrapper(data_new,
                                                                 tox_friend_by_public_key__wrapper(
                                                                         Callstate.get().friend_pubkey),
                                                                 camera_preview_size2.height,
                                                                 camera_preview_size2.width,
                                                                 capture_ts);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        /** Part of sendOutgoingVideoFrame(): rotates the camera frame by 270 degrees. */
        private void rotate_frame_270(final int ys, final int us, final int vs)
        {
            try
            {
                if (PREF__camera_get_preview_format.equals("YV12"))
                {
                    if (data_new == null)
                    {
                        data_new = new byte[data.length];
                    }
                    else if (data_new.length < data.length)
                    {
                        data_new = new byte[data.length];
                    }
                    // FIX: Pass independent strides to native rotation
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doInBackground:calling YV12rotate270 w=" + camera_preview_size2.width + " h=" + camera_preview_size2.height + " ys=" + ys + " us=" + us + " vs=" + vs);
                    }
                    data_new = YV12rotate270(data, data_new, camera_preview_size2.width,
                                             camera_preview_size2.height, ys, us, vs);
                }
                else
                {
                    if (data_new == null)
                    {
                        data_new = new byte[data.length];
                    }
                    else if (data_new.length < data.length)
                    {
                        data_new = new byte[data.length];
                    }
                    // FIX: Pass yStride to NV21 rotation
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doInBackground:calling NV21rotate270 w=" + camera_preview_size2.width + " h=" + camera_preview_size2.height + " ys=" + ys);
                    }
                    data_new = NV21rotate270(data, data_new, camera_preview_size2.width,
                                             camera_preview_size2.height, ys);
                }

                // A4: skip the raw copy on the H264 HW path (unused there).
                if (!is_h264_hw_encode_path())
                {
                    MainActivity.video_buffer_2.rewind();
                    MainActivity.video_buffer_2.put(data_new);
                }

                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doInBackground:calling toxav_video_send_frame_uv_reversed_wrapper w=" + camera_preview_size2.height + " h=" + camera_preview_size2.width);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        /** Part of sendOutgoingVideoFrame(): sends the frame rotated by 270 degrees. */
        private void send_frame_rotated_270()
        {
            try
            {
                if (PREF__UV_reversed)
                {
                    video_send_res = CallVideoSend.toxav_video_send_frame_uv_reversed_wrapper(data_new,
                                                                                              tox_friend_by_public_key__wrapper(
                                                                                                      Callstate.get().friend_pubkey),
                                                                                              camera_preview_size2.height,
                                                                                              camera_preview_size2.width,
                                                                                              capture_ts);

                    if (video_send_res != 0)
                    {
                        Log.i(TAG, "video:006:res=" + video_send_res + ":" +
                                   ToxVars.TOXAV_ERR_SEND_FRAME.value_str(video_send_res));
                    }
                }
                else
                {
                    CallVideoSend.toxav_video_send_frame_wrapper(data_new,
                                                                 tox_friend_by_public_key__wrapper(
                                                                         Callstate.get().friend_pubkey),
                                                                 camera_preview_size2.height,
                                                                 camera_preview_size2.width,
                                                                 capture_ts);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        /** Part of sendOutgoingVideoFrame(): copies the raw frame when it is not sent by the hardware encoder. */
        private void copy_raw_frame()
        {
            try
            {
                // A4: skip the raw copy on the H264 HW path (unused there).
                if (!is_h264_hw_encode_path())
                {
                    MainActivity.video_buffer_2.rewind();
                    MainActivity.video_buffer_2.put(data);
                }

                // -------------------------------------------------
                // android has the order YVU (instead of YUV) !!
                // so we need to call ..._uv_reversed here
                // -------------------------------------------------
                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "doInBackground:calling toxav_video_send_frame_uv_reversed_wrapper w=" + camera_preview_size2.width + " h=" + camera_preview_size2.height);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }


        @Override
        protected void onPostExecute(Void voids)
        {
            if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
            {
                Log.i(DEBUG_VIDEO_CAPTURE_TAG, "onPostExecute:returning buffer data.length=" + (data != null ? data.length : 0));
            }
            // Log.i(TAG, "doInBackground:end:#" + num);
            if (data != null)
            {
                // Log.i(TAG, "onPostExecute:--START--");
                // long s_time_3 = System.currentTimeMillis();

                if (mCamera != null)
                {
                    try
                    {
                        mCamera.addCallbackBuffer(
                                data); // return the data buffer for then next onPreviewFrame call (no GC)
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }

                // Log.i(TAG, "onPostExecute:--END--:" + (System.currentTimeMillis() - s_time_3) + "ms");
            }
        }

        @Override
        protected void onCancelled(Void voids)
        {
        }
    }

    class CameraPreviewCallback implements Camera.PreviewCallback
    {
        private static final String TAG = "CameraPreviewCallback";
        public proccesImageOnBackground myProccesImageOnBackground;

        private CameraPreviewCallback()
        {
            if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
            {
                Log.i(DEBUG_VIDEO_CAPTURE_TAG, "CameraPreviewCallback:constructor");
            }
            Log.i(TAG, "CameraPreviewCallback");
            // videoEncoder = new VideoEncoderFromBuffer(CameraWrapper.IMAGE_WIDTH, CameraWrapper.IMAGE_HEIGHT);
            // HINT: save timestamp here, and if there is no buffercallback within 5 seconds, reopen the camera again!
            camera_preview_call_back_ts_first_frame = -1;
        }

        public void reset()
        {
            if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
            {
                Log.i(DEBUG_VIDEO_CAPTURE_TAG, "CameraPreviewCallback:reset");
            }
            camera_preview_call_back_ts_first_frame = -1;
            camera_preview_call_back_start_ts = System.currentTimeMillis();

            Log.i(TAG, "CameraPreviewCallback:reset");
            if (myProccesImageOnBackground != null)
            {
                myProccesImageOnBackground.cancel(true);
            }
        }

        void close()
        {
            if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
            {
                Log.i(DEBUG_VIDEO_CAPTURE_TAG, "CameraPreviewCallback:close");
            }
            camera_preview_call_back_ts_first_frame = -1;
            camera_preview_call_back_start_ts = -1;

            Log.i(TAG, "CameraPreviewCallback:close");
            try
            {
                // videoEncoder.close();
            }
            catch (Exception e)  // java.lang.IllegalStateException
            {
                e.printStackTrace();
            }
        }

        @Override
        public void onPreviewFrame(final byte[] data, Camera camera)
        {
            if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
            {
                Log.i(DEBUG_VIDEO_CAPTURE_TAG, "onPreviewFrame:data.length=" + (data != null ? data.length : 0) + " camera_preview_size2=" + (camera_preview_size2 != null ? (camera_preview_size2.width + "x" + camera_preview_size2.height) : "null"));
            }
            // ----------------------------
            if (data == null)
            {
                Log.i(TAG, "onPreviewFrame:data=null");
            }
            else
            {
                copy_preview_frame_to_jni(data, camera);

                try
                {
                    if (!Callstate.get().audio_call)
                    {
                        myProccesImageOnBackground = (proccesImageOnBackground) new proccesImageOnBackground(data,
                                                                                                             this).execute();
                    }
                }
                catch (Exception ea)
                {
                    ea.printStackTrace();
                }
            }
        }

        /** Part of onPreviewFrame(): copies a camera frame into the native video buffer. */
        private void copy_preview_frame_to_jni(final byte[] data, final Camera camera)
        {
            try
            {
                if (camera_preview_call_back_ts_first_frame == -1)
                {
                    camera_preview_call_back_ts_first_frame = System.currentTimeMillis();
                    camera_preview_call_back_start_ts = -1;
                }

                if (camera_preview_size2 == null)
                {
                    try
                    {
                        Camera.Parameters p = camera.getParameters();
                        camera_preview_size2 = p.getPreviewSize();
                        Log.i(TAG,
                              "onPreviewFrame:w=" + camera_preview_size2.width + " h=" + camera_preview_size2.height +
                              " camera_video_rotate_angle=" + CameraWrapper.camera_video_rotate_angle);
                        int actual_preview_format = p.getPreviewFormat();
                        Log.i(TAG, "onPreviewFrame:ImageFormat.YV12=" + ImageFormat.YV12);
                        Log.i(TAG, "onPreviewFrame:ImageFormat.NV21=" + ImageFormat.NV21);
                        Log.i(TAG, "onPreviewFrame:actual_preview_format=" + actual_preview_format);
                        Log.i(TAG, "onPreviewFrame:buffer size=" + data.length);

                        int yStride = camera_preview_size2.width;
                        int uStride = (camera_preview_size2.width + 1) / 2;  // round up for odd widths
                        int vStride = (camera_preview_size2.width + 1) / 2;

                        int y_size = yStride * camera_preview_size2.height;
                        int u_size = uStride * (camera_preview_size2.height / 2);
                        int v_size = vStride * (camera_preview_size2.height / 2);
                        int total_size = y_size + u_size + v_size;

                        Log.i(TAG, "onPreviewFrame:yStride=" + yStride + " uStride=" + uStride + " vStride=" + vStride);
                        Log.i(TAG, "onPreviewFrame:y_size=" + y_size + " u_size=" + u_size + " v_size=" + v_size);
                        Log.i(TAG, "onPreviewFrame:total_size=" + total_size + " data.length=" + data.length);

                        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                        {
                            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "onPreviewFrame:init yStride=" + yStride + " uStride=" + uStride + " vStride=" + vStride + " total_size=" + total_size + " data.length=" + data.length);
                        }
                        // Store strides for use by rotation functions
                        camera_y_stride = yStride;
                        camera_u_stride = uStride;
                        camera_v_stride = vStride;

                        if (MainActivity.video_buffer_2 != null)
                        {
                            MainActivity.video_buffer_2 = null;
                        }

                        int frame_width_px = camera_preview_size2.width;
                        int frame_height_px = camera_preview_size2.height;
                        int buffer_size_in_bytes2 = total_size;
                        Log.i(TAG, "onPreviewFrame:YUV420 frame w=" + frame_width_px + " h=" + frame_height_px +
                                   " bytes=" + buffer_size_in_bytes2);

                        MainActivity.video_buffer_2 = ByteBuffer.allocateDirect((2 * buffer_size_in_bytes2) + 1);
                        MainActivity.set_JNI_video_buffer2(MainActivity.video_buffer_2, frame_width_px, frame_height_px);
                    }
                    catch (Exception e2)
                    {
                        e2.printStackTrace();
                        camera_preview_size2 = null;
                        Log.i(TAG, "onPreviewFrame:EE1:" + e2.getMessage());
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }

    // FIX: Output is tightly packed with stride = imageHeight (rotated width)
    public static byte[] NV21rotate90(byte[] data, byte[] output, int imageWidth, int imageHeight, int inputStride)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "NV21rotate90:imageWidth=" + imageWidth + " imageHeight=" + imageHeight + " inputStride=" + inputStride + " data.length=" + (data != null ? data.length : 0) + " output.length=" + (output != null ? output.length : 0));
        }
        // After 90° CW: output is imageHeight × imageWidth, tightly packed
        int outW = imageHeight;
        int outH = imageWidth;

        // Rotate the Y luma: read with inputStride, write tightly packed
        int i = 0;
        for (int x = 0; x < imageWidth; x++)
        {
            for (int y = imageHeight - 1; y >= 0; y--)
            {
                output[i++] = data[y * inputStride + x];
            }
        }

        // Rotate the U and V color components (NV21 = interleaved VUVU)
        int yInPlaneSize = inputStride * imageHeight;
        int halfH = imageHeight / 2;
        // Output UV starts after tightly-packed Y plane (outW * outH bytes)
        i = outW * outH + (outW * outH / 2) - 1;
        for (int x = imageWidth - 1; x > 0; x = x - 2)
        {
            for (int y = 0; y < halfH; y++)
            {
                output[i--] = data[yInPlaneSize + (y * inputStride) + x];
                output[i--] = data[yInPlaneSize + (y * inputStride) + (x - 1)];
            }
        }
        return output;
    }

    // FIX: Output is tightly packed with stride = imageHeight (rotated width)
    public static byte[] YUV420rotate90(byte[] data, byte[] output, int imageWidth, int imageHeight)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "YUV420rotate90:imageWidth=" + imageWidth + " imageHeight=" + imageHeight + " data.length=" + (data != null ? data.length : 0) + " output.length=" + (output != null ? output.length : 0));
        }
        // After 90° CW: output is imageHeight × imageWidth, tightly packed
        int outW = imageHeight;
        int outH = imageWidth;

        // Rotate the Y luma
        int i = 0;
        for (int x = 0; x < imageWidth; x++)
        {
            for (int y = imageHeight - 1; y >= 0; y--)
            {
                output[i++] = data[y * imageWidth + x];
            }
        }

        // Rotate the U and V color components
        int size = imageWidth * imageHeight;
        int outSize = outW * outH;
        int uv = outSize / YUV_UV_DIV;
        int j = size;
        for (int x = 0; x < (imageWidth / 2); x++)
        {
            for (int y = (imageHeight / 2) - 1; y >= 0; y--)
            {
                try
                {
                    output[i] = data[j + (y * (imageWidth / 2) + x)];
                    output[i + uv] = data[j + (imageWidth * imageHeight / YUV_UV_DIV) + (y * (imageWidth / 2) + x)];
                }
                catch (Exception e)
                {
                }
                i++;
            }
        }
        return output;
    }

    // FIX: Output is tightly packed with stride = imageWidth (dimensions unchanged)
    public static byte[] NV21rotate180(byte[] data, byte[] output, int imageWidth, int imageHeight, int inputStride)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "NV21rotate180:imageWidth=" + imageWidth + " imageHeight=" + imageHeight + " inputStride=" + inputStride + " data.length=" + (data != null ? data.length : 0) + " output.length=" + (output != null ? output.length : 0));
        }
        // 180°: dimensions unchanged, output tightly packed with stride = imageWidth
        int count = 0;
        int yInPlaneSize = inputStride * imageHeight;
        for (int y = imageHeight - 1; y >= 0; y--)
        {
            int srcRow = y * inputStride;
            for (int x = imageWidth - 1; x >= 0; x--)
            {
                output[count++] = data[srcRow + x];
            }
        }
        // UV plane: input UV starts at yInPlaneSize, read with inputStride
        for (int y = (imageHeight / 2) - 1; y >= 0; y--)
        {
            int srcUVRow = yInPlaneSize + y * inputStride;
            for (int x = imageWidth - 1; x > 0; x -= 2)
            {
                output[count++] = data[srcUVRow + x - 1];
                output[count++] = data[srcUVRow + x];
            }
        }
        return output;
    }

    // FIX: Output is tightly packed with stride = imageHeight (rotated width)
    public static byte[] NV21rotate270(byte[] data, byte[] output, int imageWidth, int imageHeight, int inputStride)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "NV21rotate270:imageWidth=" + imageWidth + " imageHeight=" + imageHeight + " inputStride=" + inputStride + " data.length=" + (data != null ? data.length : 0) + " output.length=" + (output != null ? output.length : 0));
        }
        // After 270° CW: output is imageHeight × imageWidth, tightly packed
        int outW = imageHeight;
        int outH = imageWidth;

        // Rotate the Y luma: read with inputStride, write tightly packed
        int i = 0;
        for (int x = imageWidth - 1; x >= 0; x--)
        {
            for (int y = 0; y < imageHeight; y++)
            {
                output[i++] = data[y * inputStride + x];
            }
        }

        // Rotate the U and V color components
        int yInPlaneSize = inputStride * imageHeight;
        int halfH = imageHeight / 2;
        // Output UV starts after tightly-packed Y plane
        i = outW * outH;
        for (int x = imageWidth - 1; x >= 0; x -= 2)
        {
            for (int y = 0; y < halfH; y++)
            {
                output[i++] = data[yInPlaneSize + (y * inputStride) + x - 1];
                output[i++] = data[yInPlaneSize + (y * inputStride) + x];
            }
        }
        return output;
    }

    // YV12 wrappers pass strides to native; native writes tightly-packed output
    public static byte[] YV12rotate90(byte[] data, byte[] output, int imageWidth, int imageHeight,
                                      int yStride, int uStride, int vStride)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "YV12rotate90:imageWidth=" + imageWidth + " imageHeight=" + imageHeight + " yStride=" + yStride + " uStride=" + uStride + " vStride=" + vStride + " data.length=" + (data != null ? data.length : 0) + " output.length=" + (output != null ? output.length : 0));
        }
        yv12Rotate90_native(data, output, imageWidth, imageHeight, yStride, uStride, vStride);
        return output;
    }

    public static byte[] YV12rotate180(byte[] data, byte[] output, int imageWidth, int imageHeight,
                                       int yStride, int uStride, int vStride)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "YV12rotate180:imageWidth=" + imageWidth + " imageHeight=" + imageHeight + " yStride=" + yStride + " uStride=" + uStride + " vStride=" + vStride + " data.length=" + (data != null ? data.length : 0) + " output.length=" + (output != null ? output.length : 0));
        }
        yv12Rotate180_native(data, output, imageWidth, imageHeight, yStride, uStride, vStride);
        return output;
    }

    public static byte[] YV12rotate270(byte[] data, byte[] output, int imageWidth, int imageHeight,
                                       int yStride, int uStride, int vStride)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "YV12rotate270:imageWidth=" + imageWidth + " imageHeight=" + imageHeight + " yStride=" + yStride + " uStride=" + uStride + " vStride=" + vStride + " data.length=" + (data != null ? data.length : 0) + " output.length=" + (output != null ? output.length : 0));
        }
        yv12Rotate270_native(data, output, imageWidth, imageHeight, yStride, uStride, vStride);
        return output;
    }
}
