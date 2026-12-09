package com.zoffcc.applications.trifa;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;

import static com.zoffcc.applications.trifa.CallingActivity.VIDEO_ROTATION_LOCK;
import static com.zoffcc.applications.trifa.CallingActivity.device_orientation;

public class CustomVideoImageView extends androidx.appcompat.widget.AppCompatImageView implements View.OnTouchListener
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_90 = 90;
    private static final int VALUE_270 = 270;
    private static final int VALUE_180 = 180;

    private static final String TAG = "trifa.CustomVImgVw";
    private static Matrix matrix = new Matrix();

    private static boolean matrix_was_reset = false;


    public CustomVideoImageView(Context context)
    {
        this(context, null, 0);
        this.setScaleType(ScaleType.FIT_CENTER);
        this.setOnTouchListener(this);
        matrix_was_reset = true;
    }

    public CustomVideoImageView(Context context, AttributeSet attrs)
    {
        this(context, attrs, 0);
        this.setScaleType(ScaleType.FIT_CENTER);
        this.setOnTouchListener(this);
        matrix_was_reset = true;
    }

    public CustomVideoImageView(Context context, AttributeSet attrs, int defStyle)
    {
        super(context, attrs, defStyle);
        this.setScaleType(ScaleType.FIT_CENTER);
        this.setOnTouchListener(this);
        matrix_was_reset = true;
    }

    @Override
    public void onSizeChanged(int w, int h, int oldw, int oldh)
    {
        super.onSizeChanged(w, h, oldw, oldh);

        matrix_was_reset = true;
    }

    public static void video_output_orentation_update()
    {
        matrix.reset();
        matrix_was_reset = true;
    }

    // FLOW av-video | in | ui | render incoming video frame to surface
    public void setBitmap(Bitmap bitmap)
    {
        synchronized(VIDEO_ROTATION_LOCK)
        {
            if (bitmap != null)
            {
                if (!bitmap.isRecycled())
                {
                    if (matrix_was_reset)
                    {
                        try
                        {
                            int rot_needed = 0;

                            if (device_orientation == VALUE_90)
                            {
                                Log.i(TAG, "rot_dev:270");
                                rot_needed = VALUE_270;
                            }
                            else if (device_orientation == VALUE_270)
                            {
                                Log.i(TAG, "rot_dev:90");
                                rot_needed = VALUE_90;
                            }
                            else if (device_orientation == VALUE_180)
                            {
                                Log.i(TAG, "rot_dev:180");
                                rot_needed = VALUE_180;
                            }
                            else
                            {
                                Log.i(TAG, "rot_dev:0");
                                rot_needed = 0;
                            }

                            // (6) Opt-in correct-aspect mode: the call
                            // activity already sized/centered this view to
                            // the video aspect. Do not apply the legacy
                            // rotation scale hack here. Default "current"
                            // mode keeps the old code path below unchanged.
                            if (MainActivity.incoming_video_correct_aspect())
                            {
                                this.setScaleType(ScaleType.FIT_CENTER);
                                this.setScaleX(1.0f);
                                this.setScaleY(1.0f);
                                this.setRotation(rot_needed);
                                matrix_was_reset = false;
                            }
                            else
                            {
                                // "current" aspect mode: CENTER_CROP fills the video
                                // box. The call activity sizes that box for the real
                                // screen orientation AND stops it from growing once
                                // less than 50% of the incoming frame area would
                                // remain visible. So this view only does a plain
                                // CENTER_CROP; no extra rotation scale-up is needed.
                                // If the box is smaller than the screen, the black
                                // background shows as bars around it.
                                this.setScaleType(ScaleType.CENTER_CROP);
                                this.setScaleX(1.0f);
                                this.setScaleY(1.0f);
                                this.setRotation(rot_needed);

                                matrix_was_reset = false;
                            }
                        }
                        catch (Exception e)
                        {
                            // e.printStackTrace();
                            // System.out.println("rot_dev:ERR:" + e.getMessage());
                        }
                    }


                    if (!bitmap.isRecycled())
                    {
                        // The worker mutates this SAME reusable bitmap in
                        // place every frame. setImageBitmap() would allocate
                        // a new BitmapDrawable and requestLayout(), forcing a
                        // full traversal at camera fps (the main-thread hog).
                        // Same bitmap already shown -> just invalidate();
                        // setPixels() bumped the generation id so HWUI
                        // re-uploads the texture on the render thread.
                        final Drawable current = getDrawable();
                        if ((current instanceof BitmapDrawable) &&
                            (((BitmapDrawable) current).getBitmap() == bitmap))
                        {
                            invalidate();
                        }
                        else
                        {
                            setImageBitmap(bitmap);
                        }
                    }
                }
            }
        }
    }

    @Override
    public boolean onTouch(View v, MotionEvent event)
    {
        return false;
    }


}
