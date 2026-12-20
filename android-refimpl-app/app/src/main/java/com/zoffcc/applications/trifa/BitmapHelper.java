package com.zoffcc.applications.trifa;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;
import androidx.core.content.ContextCompat;
import androidx.exifinterface.media.ExifInterface;

/**
 * Bitmap helpers: drawable to bitmap, scaling, EXIF rotation and the icon in
 * the main screen header.
 * <p>
 * Moved out of HelperGeneric to keep that class smaller.
 */
public class BitmapHelper
{
    private static final String TAG = "trifa.BitmapHelper";

    private static final int ROT_90 = 90;
    private static final int ROT_180 = 180;
    private static final int ROT_270 = 270;
    private static final float GLOW_RADIUS = 12f;
    private static final float GLOW_RADIUS_BIG = 16f;
    private static final int DOT_OUTLINE_PX = 7;

    public static boolean need_rotate_image_to_exif(Bitmap bitmap, String filename_with_path)
    {
        try
        {
            ExifInterface exifInterface = new ExifInterface(filename_with_path);
            int orientation = exifInterface.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                                                            ExifInterface.ORIENTATION_UNDEFINED);
            switch (orientation)
            {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return true;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return true;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return true;
                default:
                    return false;
            }
        }
        catch (Exception e)
        {
            return false;
        }
    }

    public static Bitmap rotate_image_to_exif(Bitmap bitmap, String filename_with_path)
    {
        try
        {
            ExifInterface exifInterface = new ExifInterface(filename_with_path);
            int orientation = exifInterface.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                                                            ExifInterface.ORIENTATION_UNDEFINED);
            Matrix matrix = new Matrix();
            int w = bitmap.getWidth();
            int h = bitmap.getHeight();

            // Log.i(TAG, "rotate_image_to_exif:orig w x h=" + w + " " + h);

            switch (orientation)
            {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    matrix.postRotate(ROT_90);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    matrix.postRotate(ROT_180);
                    break;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    matrix.postRotate(ROT_270);
                    break;
                default:
                    return bitmap;
            }
            Bitmap out = Bitmap.createBitmap(bitmap, 0, 0, w, h, matrix, true);
            // Log.i(TAG, "rotate_image_to_exif:new w x h=" + out.getWidth() + " " + out.getHeight());
            return out;
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return bitmap;
        }
    }

    public static Bitmap scale_bitmap_keep_aspect(Bitmap originalImage, int width, int height)
    {
        Bitmap background = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);

        float originalWidth = originalImage.getWidth();
        float originalHeight = originalImage.getHeight();

        // Log.i(TAG, "scale_bitmap_keep_aspect:orig w x h=" + originalWidth + " " + originalHeight);

        Canvas canvas = new Canvas(background);

        float scale = width / originalWidth;

        float xTranslation = 0.0f;
        float yTranslation = (height - originalHeight * scale) / 2.0f;

        Matrix transformation = new Matrix();
        transformation.postTranslate(xTranslation, yTranslation);
        transformation.preScale(scale, scale);

        Paint paint = new Paint();
        paint.setFilterBitmap(true);

        canvas.drawBitmap(originalImage, transformation, paint);

        // Log.i(TAG, "scale_bitmap_keep_aspect:new w x h=" + background.getWidth() + " " + background.getHeight());

        return background;
    }

    public static Bitmap drawableToBitmap(Drawable drawable)
    {
        if (drawable instanceof BitmapDrawable)
        {
            return ((BitmapDrawable) drawable).getBitmap();
        }

        int width = drawable.getIntrinsicWidth();
        width = width > 0 ? width : 1;
        int height = drawable.getIntrinsicHeight();
        height = height > 0 ? height : 1;

        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
        drawable.draw(canvas);

        return bitmap;
    }

    /**
     * Draw the TRIfA app icon for the main list top bar, including the state
     * of our own toxproxy.
     *
     * The old version only blurred the silhouette of the icon, which was
     * very hard to see. The icon now gets two clear signals:
     *   1. a soft glow around the whole icon
     *   2. a solid status dot in the lower right corner, separated from the
     *      icon by a ring in the header color
     * Both use the same status color:
     *   green = proxy connected, yellow = connecting, red = offline,
     *   grey  = no own proxy configured.
     *
     * @param blur_color the status color to use
     */
    static void draw_main_top_icon__real(ImageView view, Context c, int blur_color, boolean is_fg)
    {
        try
        {
            view.setBackgroundColor(Color.TRANSPARENT);

            Drawable d = c.getResources().getDrawable(R.drawable.web_hi_res_512);
            Drawable currentState = d.getCurrent();
            if (!(currentState instanceof BitmapDrawable))
            {
                return;
            }

            draw_icon_glow(view, c, blur_color, currentState);
        }
        catch (Exception e)
        {
        }
    }

    /** Part of draw_main_top_icon__real(): draws the icon with its glow and dot. */
    private static void draw_icon_glow(final ImageView view, final Context c, final int blur_color, final Drawable currentState) throws Exception
    {
        Bitmap source = ((BitmapDrawable) currentState).getBitmap();

        // Everything is drawn into a fixed size working bitmap, so the
        // glow and the dot always have the same proportions, no matter
        // how big the source image is.
        //
        // Sizes are in "working pixels" of that 256x256 bitmap:
        //   canvas_size  whole bitmap
        //   icon_size    the app icon, centered, with a margin left for
        //                the glow so the glow is not cut off
        //   dot_radius   the status dot in the lower right corner
        final int canvas_size = 256;
        final int icon_size = 208;
        final int icon_left = (canvas_size - icon_size) / 2;
        final int icon_top = (canvas_size - icon_size) / 2;
        final int dot_radius = 26;
        final int dot_center_x = canvas_size - dot_radius - 14;
        final int dot_center_y = canvas_size - dot_radius - 14;

        Bitmap result = Bitmap.createBitmap(canvas_size, canvas_size, Bitmap.Config.ARGB_8888);

        // DENSITY_NONE means "these are plain pixels, do not scale them
        // for the screen density". Without it Android may scale the
        // bitmap again when it is put into the ImageView, which made the
        // icon far too big for the top bar.
        result.setDensity(Bitmap.DENSITY_NONE);

        Canvas canvas = new Canvas(result);

        // --- 1. soft glow around the icon -------------------------------
        Bitmap alpha = Bitmap.createScaledBitmap(source.extractAlpha(), icon_size, icon_size, true);
        Paint glow_paint = new Paint();
        float glow_radius = GLOW_RADIUS;
        if (HelperGeneric.is_nightmode_active(c))
        {
            // on a dark background the glow has to be a bit wider
            glow_radius = GLOW_RADIUS_BIG;
        }
        glow_paint.setMaskFilter(new BlurMaskFilter(glow_radius, BlurMaskFilter.Blur.OUTER));
        glow_paint.setColor(blur_color);
        // drawing it twice makes the glow clearly visible without
        // turning it into a hard outline
        canvas.drawBitmap(alpha, icon_left, icon_top, glow_paint);
        canvas.drawBitmap(alpha, icon_left, icon_top, glow_paint);

        // --- 2. the app icon itself -------------------------------------
        Bitmap icon = Bitmap.createScaledBitmap(source, icon_size, icon_size, true);
        canvas.drawBitmap(icon, icon_left, icon_top, null);

        // --- 3. small status dot in the corner --------------------------
        // The outline uses the header color, so the dot is separated
        // from the icon on the light and on the dark theme.
        Paint dot_outline = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot_outline.setStyle(Paint.Style.FILL);
        dot_outline.setColor(ContextCompat.getColor(c, R.color.main_list_header));
        canvas.drawCircle(dot_center_x, dot_center_y, dot_radius + DOT_OUTLINE_PX, dot_outline);

        Paint dot_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot_paint.setStyle(Paint.Style.FILL);
        dot_paint.setColor(blur_color);
        canvas.drawCircle(dot_center_x, dot_center_y, dot_radius, dot_paint);

        view.setImageBitmap(result);
    }
}
