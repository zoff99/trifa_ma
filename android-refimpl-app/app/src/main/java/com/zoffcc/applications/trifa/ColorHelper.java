package com.zoffcc.applications.trifa;

import android.graphics.Color;
import android.util.Log;
import static android.graphics.Color.blue;
import static android.graphics.Color.green;
import static android.graphics.Color.red;

/**
 * Small color helpers: darker, lighter, dark or light, and a stable color
 * bucket for a key.
 * <p>
 * Moved out of HelperGeneric to keep that class smaller.
 */
public class ColorHelper
{
    private static final String TAG = "trifa.ColorHelper";

    private static final int HEX_BASE = 16;
    private static final int HASH_POS_4 = 4;
    private static final int HASH_POS_3 = 3;
    private static final int HASH_MUL_3 = 3;
    private static final double LUMA_R = 0.299;
    private static final double LUMA_G = 0.587;
    private static final double LUMA_B = 0.114;
    private static final int LUMA_DARK_MAX = 146;
    private static final int COLOR_MAX = 255;

    static int hash_to_bucket(String hash_value, int number_of_buckets)
    {
        try
        {
            int ret = 0;
            int value = (Integer.parseInt(hash_value.substring(hash_value.length() - 1, hash_value.length() - 0), HEX_BASE) +
                         (Integer.parseInt(hash_value.substring(hash_value.length() - 2, hash_value.length() - 1), HEX_BASE) *
                          HEX_BASE) +
                         (Integer.parseInt(hash_value.substring(hash_value.length() - HASH_POS_3, hash_value.length() - 2), HEX_BASE) *
                          (HEX_BASE * 2)) +
                         (Integer.parseInt(hash_value.substring(hash_value.length() - HASH_POS_4, hash_value.length() - HASH_POS_3), HEX_BASE) *
                          (HEX_BASE * HASH_MUL_3)));

            // Log.i(TAG, "hash_to_bucket:value=" + value);

            ret = (value % number_of_buckets);

            return ret;
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "hash_to_bucket:EE:" + e.getMessage());
            return 0;
        }
    }

    public static boolean isColorDarkBrightness(int color)
    {
        double luminosity = Math.sqrt(Math.pow(Color.red(color), 2) * LUMA_R + Math.pow(Color.green(color), 2) * LUMA_G +
                                      Math.pow(Color.blue(color), 2) * LUMA_B);

        if (luminosity > LUMA_DARK_MAX)
        {
            return false;
        }
        else
        {
            return true;
        }
    }

    public static int lightenColor(int inColor, float inAmount)
    {
        return Color.argb(Color.alpha(inColor), (int) Math.min(COLOR_MAX, red(inColor) + COLOR_MAX * inAmount),
                          (int) Math.min(COLOR_MAX, green(inColor) + COLOR_MAX * inAmount),
                          (int) Math.min(COLOR_MAX, blue(inColor) + COLOR_MAX * inAmount));
    }

    public static int darkenColor(int inColor, float inAmount)
    {
        return Color.argb(Color.alpha(inColor), (int) Math.max(0, red(inColor) - COLOR_MAX * inAmount),
                          (int) Math.max(0, green(inColor) - COLOR_MAX * inAmount),
                          (int) Math.max(0, blue(inColor) - COLOR_MAX * inAmount));
    }
}
