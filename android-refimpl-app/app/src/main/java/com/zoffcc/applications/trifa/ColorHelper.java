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

    private static final int VALUE_16 = 16;
    private static final int VALUE_4 = 4;
    private static final int VALUE_3 = 3;
    private static final double VALUE_0_299 = 0.299;
    private static final double VALUE_0_587 = 0.587;
    private static final double VALUE_0_114 = 0.114;
    private static final int VALUE_146 = 146;
    private static final int VALUE_255 = 255;

    static int hash_to_bucket(String hash_value, int number_of_buckets)
    {
        try
        {
            int ret = 0;
            int value = (Integer.parseInt(hash_value.substring(hash_value.length() - 1, hash_value.length() - 0), VALUE_16) +
                         (Integer.parseInt(hash_value.substring(hash_value.length() - 2, hash_value.length() - 1), VALUE_16) *
                          VALUE_16) +
                         (Integer.parseInt(hash_value.substring(hash_value.length() - VALUE_3, hash_value.length() - 2), VALUE_16) *
                          (VALUE_16 * 2)) +
                         (Integer.parseInt(hash_value.substring(hash_value.length() - VALUE_4, hash_value.length() - VALUE_3), VALUE_16) *
                          (VALUE_16 * VALUE_3)));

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
        double luminosity = Math.sqrt(Math.pow(Color.red(color), 2) * VALUE_0_299 + Math.pow(Color.green(color), 2) * VALUE_0_587 +
                                      Math.pow(Color.blue(color), 2) * VALUE_0_114);

        if (luminosity > VALUE_146)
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
        return Color.argb(Color.alpha(inColor), (int) Math.min(VALUE_255, red(inColor) + VALUE_255 * inAmount),
                          (int) Math.min(VALUE_255, green(inColor) + VALUE_255 * inAmount),
                          (int) Math.min(VALUE_255, blue(inColor) + VALUE_255 * inAmount));
    }

    public static int darkenColor(int inColor, float inAmount)
    {
        return Color.argb(Color.alpha(inColor), (int) Math.max(0, red(inColor) - VALUE_255 * inAmount),
                          (int) Math.max(0, green(inColor) - VALUE_255 * inAmount),
                          (int) Math.max(0, blue(inColor) - VALUE_255 * inAmount));
    }
}
