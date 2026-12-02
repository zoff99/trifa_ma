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

import android.content.Context;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.hardware.Camera;
import android.util.AttributeSet;
import android.util.Log;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.List;

import static com.zoffcc.applications.trifa.CallingActivity.toggle_osd_views;

public class CameraSurfacePreview extends SurfaceView implements SurfaceHolder.Callback
{

    public static final String TAG = "trifa.CameraSurfacePrv";
    SurfaceHolder mSurfaceHolder;
    Context mContext;
    static List<Camera.Size> mSupportedPreviewSizes = null;
    static Camera.Size mPreviewSize = null;
    private float my_alpha = 1.0f;

    // Portrait width/height ratio of the camera preview (after the 90 deg
    // display rotation). Used to center-crop the preview into its box so the
    // video fills the box without distortion. Default 480x640 = 3:4.
    private static volatile float s_preview_aspect = 0.75f;
    private static CameraSurfacePreview s_instance = null;

    CameraWrapper mCameraWrapper;

    @SuppressWarnings("deprecation")
    public CameraSurfacePreview(Context context, AttributeSet attrs)
    {
        super(context, attrs);
        this.my_alpha = 1.0f;
        this.mSurfaceHolder = getHolder();
        this.mContext = getContext();
        s_instance = this;
        this.mSurfaceHolder.setFormat(PixelFormat.TRANSPARENT);
        this.mSurfaceHolder.setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
        this.mSurfaceHolder.addCallback(this);
    }

    /**
     * Sets the portrait preview aspect (width/height) and re-lays-out so the
     * preview center-crops to fill its box while keeping the correct ratio.
     */
    public static void setPreviewAspectRatio(float width, float height)
    {
        try
        {
            if (height > 0f && width > 0f)
            {
                s_preview_aspect = width / height;
            }
            if (s_instance != null)
            {
                s_instance.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        if (s_instance != null)
                        {
                            s_instance.requestLayout();
                        }
                    }
                });
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private Camera.Size getOptimalPreviewSize_2(List<Camera.Size> sizes, int w, int h)
    {
        final double ASPECT_TOLERANCE = 0.1;
        double targetRatio = (double) h / w;

        if (sizes == null)
        {
            return null;
        }

        Camera.Size optimalSize = null;
        double minDiff = Double.MAX_VALUE;

        int targetHeight = h;

        for (Camera.Size size : sizes)
        {
            double ratio = (double) size.height / size.width;
            if (Math.abs(ratio - targetRatio) > ASPECT_TOLERANCE)
            {
                continue;
            }

            if (Math.abs(size.height - targetHeight) < minDiff)
            {
                optimalSize = size;
                minDiff = Math.abs(size.height - targetHeight);
            }
        }

        if (optimalSize == null)
        {
            minDiff = Double.MAX_VALUE;
            for (Camera.Size size : sizes)
            {
                if (Math.abs(size.height - targetHeight) < minDiff)
                {
                    optimalSize = size;
                    minDiff = Math.abs(size.height - targetHeight);
                }
            }
        }

        return optimalSize;
    }

    private Camera.Size getOptimalPreviewSize_1(List<Camera.Size> sizes, int w, int h)
    {
        final double ASPECT_TOLERANCE = 0.1;
        double targetRatio = (double) h / w;

        if (sizes == null)
        {
            return null;
        }

        Camera.Size optimalSize = null;
        double minDiff = Double.MAX_VALUE;

        int targetHeight = h;

        for (Camera.Size size : sizes)
        {
            double ratio = (double) size.width / size.height;
            if (Math.abs(ratio - targetRatio) > ASPECT_TOLERANCE)
            {
                continue;
            }
            if (Math.abs(size.height - targetHeight) < minDiff)
            {
                optimalSize = size;
                minDiff = Math.abs(size.height - targetHeight);
            }
        }

        if (optimalSize == null)
        {
            minDiff = Double.MAX_VALUE;
            for (Camera.Size size : sizes)
            {
                if (Math.abs(size.height - targetHeight) < minDiff)
                {
                    optimalSize = size;
                    minDiff = Math.abs(size.height - targetHeight);
                }
            }
        }
        return optimalSize;
    }

    /**
     * Punches a ROUNDED transparent hole in the app window instead of the
     * default rectangular one. The preview surface stays rectangular behind
     * the window, but only the rounded region is revealed, so the tile corners
     * show whatever is behind (the incoming video) instead of a solid mask.
     * No TextureView is used.
     */
    @Override
    public boolean gatherTransparentRegion(Region region)
    {
        try
        {
            if (region == null || getVisibility() != VISIBLE || getWidth() <= 0 || getHeight() <= 0)
            {
                return false;
            }
            int[] loc = new int[2];
            getLocationInWindow(loc);
            Rect bounds = new Rect(loc[0], loc[1], loc[0] + getWidth(), loc[1] + getHeight());
            float radius = convertDpToPixels(20, getContext());
            Path path = new Path();
            path.addRoundRect(new RectF(bounds), radius, radius, Path.Direction.CW);
            Region rounded = new Region();
            rounded.setPath(path, new Region(bounds));
            region.op(rounded, Region.Op.UNION);
            return true;
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return super.gatherTransparentRegion(region);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event)
    {
        if ((event.getAction() == MotionEvent.ACTION_DOWN) || (event.getAction() == MotionEvent.ACTION_CANCEL))
        {
            if (my_alpha == 1.0f)
            {
                // make view INVISIBLE (totally transparent)
                my_alpha = 0.0f;
                this.setAlpha(0.0f);
                toggle_osd_views(false, false);
            }
            else
            {
                // make view visible
                my_alpha = 1.0f;
                this.setAlpha(1.0f);
                toggle_osd_views(true, false);
            }
            return true;
        }
        else
        {
            return false;
        }
    }

    public static int convertDpToPixels(float dp, Context context)
    {
        int px = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
                                                 context.getResources().getDisplayMetrics());
        return px;
    }

    public static int convertSpToPixels(float sp, Context context)
    {
        int px = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp,
                                                 context.getResources().getDisplayMetrics());
        return px;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec)
    {
        Log.i(TAG, "onMeasure");
        int width = resolveSize(getSuggestedMinimumWidth(), widthMeasureSpec);
        int height = resolveSize(getSuggestedMinimumHeight(), heightMeasureSpec);
        // setMeasuredDimension(width, height);


        // TODO: HINT: mSupportedPreviewSizes here is always NULL, because it gets only set after we get here
        //             hard code 640x480 for now. 3g networks can't handle too much more anyways when moving around
        if (mSupportedPreviewSizes != null)
        {
            // mPreviewSize = getOptimalPreviewSize_1(mSupportedPreviewSizes, width, height);
            // Log.i(TAG, "mOptimalPreviewSize(1)=" + mPreviewSize.width + "," + mPreviewSize.height);
            mPreviewSize = getOptimalPreviewSize_2(mSupportedPreviewSizes, width, height);
            Log.i(TAG, "mOptimalPreviewSize(2)=" + mPreviewSize.width + "," + mPreviewSize.height);
        }

        // Fill the surrounding box and center-crop, keeping the camera's
        // aspect ratio. The parent box clips the overflow, so the video always
        // covers the whole tile instead of leaving an empty letterbox gap.
        final int boxW = MeasureSpec.getSize(widthMeasureSpec);
        final int boxH = MeasureSpec.getSize(heightMeasureSpec);
        if (boxW > 0 && boxH > 0)
        {
            float aspect = s_preview_aspect;
            if (aspect <= 0f)
            {
                aspect = 0.75f;
            }
            final float boxAspect = (float) boxW / (float) boxH;
            int coverW;
            int coverH;
            if (boxAspect < aspect)
            {
                coverH = boxH;
                coverW = Math.round(boxH * aspect);
            }
            else
            {
                coverW = boxW;
                coverH = Math.round(boxW / aspect);
            }
            setMeasuredDimension(coverW, coverH);
            return;
        }
        width = convertDpToPixels(168, getContext());
        height = convertDpToPixels(224, getContext());
        setMeasuredDimension(width, height);
        if (2 == 1 + 1)
        {
            return;
        }
        // HINT: TODO: 120x160 has to match up with camera resolution and
        //       camera_surfaceview in acticty_calling.xml
        //       !!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!1

        if (mPreviewSize != null)
        {
            float ratio;
            if (mPreviewSize.height >= mPreviewSize.width)
            {
                ratio = (float) mPreviewSize.height / (float) mPreviewSize.width;
            }
            else
            {
                ratio = (float) mPreviewSize.width / (float) mPreviewSize.height;
            }

            Log.i(TAG, "ratio=" + ratio + " w=" + width + " h=" + height + " wmin=" + widthMeasureSpec + " hmin=" +
                       heightMeasureSpec);

            // One of these methods should be used, second method squishes preview slightly
            setMeasuredDimension(width, (int) (width * ratio));
            //  setMeasuredDimension((int) (width * ratio), height);
        }
        else
        {
            setMeasuredDimension(width, height);
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder)
    {
        Log.i(TAG, "surfaceCreated...");

        try
        {
            Log.i(TAG, "surfaceCreated:re init camera:START");
            // CallingActivity.reinit_camera(CallingActivity.ca);
            Log.i(TAG, "surfaceCreated:re init camera:READY");
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "surfaceCreated:EE1:" + e.getMessage());
        }

    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height)
    {
        Log.i(TAG, "surfaceChanged...");
        //        try
        //        {
        //            CameraWrapper.mCamera.startPreview();
        //        }
        //        catch (Exception e)
        //        {
        //            e.printStackTrace();
        //            Log.i(TAG, "surfaceChanged:EE1:" + e.getMessage());
        //        }
        //
        //        try
        //        {
        //            CameraWrapper.mCamera.startPreview();
        //        }
        //        catch (Exception e)
        //        {
        //            e.printStackTrace();
        //            Log.i(TAG, "surfaceChanged:EE2:" + e.getMessage());
        //        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder)
    {
        Log.i(TAG, "surfaceDestroyed...");
        try
        {
            CameraWrapper.getInstance().doStopCamera();
        }
        catch (Exception e)
        {
            Log.i(TAG, "surfaceDestroyed:EE01:" + e.getMessage());
        }
    }

    public SurfaceHolder getSurfaceHolder()
    {
        return this.mSurfaceHolder;
    }
}
