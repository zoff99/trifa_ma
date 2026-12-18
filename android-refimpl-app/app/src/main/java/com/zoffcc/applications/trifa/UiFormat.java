package com.zoffcc.applications.trifa;

import java.util.Date;

/**
 * Turns numbers, sizes, times and dates into short texts for the screen.
 * <p>
 * Moved out of HelperGeneric to keep that class smaller.
 */
public class UiFormat
{
    private static final String TAG = "trifa.UiFormat";

    private static final int VALUE_3600 = 3600;
    private static final int VALUE_60 = 60;
    private static final int VALUE_1000 = 1000;
    // Human readable byte sizes for the UI (see format_bytes_for_ui).
    // One step is 1024 bytes. A shown number never has 4 digits: from 1000
    // on, the next unit is used ("1.0 MB" instead of "1023 KB").
    private static final long BYTES_UI_UNIT_STEP = 1024L;
    private static final double BYTES_UI_NEXT_UNIT_FROM = 1000.0;
    // below this value one decimal is shown ("2.4 MB"), from it a whole number ("842 MB")
    private static final double BYTES_UI_ONE_DECIMAL_BELOW = 9.95;
    private static final double BYTES_UI_TENTHS = 10.0;
    private static final String[] BYTES_UI_UNITS = {"B", "KB", "MB", "GB", "TB"};

    /**
     * Returns a translated text from strings.xml for code that has no Context at hand.
     * Never throws: while the app context is not ready an empty text is returned.
     */
    public static String text(final int string_res_id)
    {
        try
        {
            if (MainActivity.context_s != null)
            {
                return MainActivity.context_s.getString(string_res_id);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return "";
    }

    /**
     * Like text(int), but first uses the given Context (for example a Service
     * that runs before the main screen was ever opened). Never throws.
     */
    public static String text(final android.content.Context c, final int string_res_id)
    {
        try
        {
            if (c != null)
            {
                return c.getString(string_res_id);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return text(string_res_id);
    }

    public static String format_timeduration_from_seconds(long seconds)
    {
        String positive = "";
        final long absSeconds = Math.abs(seconds);
        // Log.i(TAG,"format_timeduration_from_seconds:seconds="+seconds+" absSeconds="+absSeconds);
        int hours = (int) (absSeconds / VALUE_3600);

        if (hours < 1)
        {
            positive = String.format("%02d:%02d", (absSeconds % VALUE_3600) / VALUE_60, absSeconds % VALUE_60);
        }
        else
        {
            positive = String.format("%d:%02d:%02d", hours, (absSeconds % VALUE_3600) / VALUE_60, absSeconds % VALUE_60);
        }

        return seconds < 0 ? "-" + positive : positive;
    }

    static String long_date_time_format_for_filename(long timestamp_in_millis)
    {
        try
        {
            return MainActivity.df_date_time_long_for_filename.format(new Date(timestamp_in_millis));
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return "_Datetime_ERROR_";
        }
    }

    static String long_date_time_format_or_empty(long timestamp_in_millis)
    {
        try
        {
            return MainActivity.df_date_time_long.format(new Date(timestamp_in_millis));
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return "";
        }
    }

    static String only_date_time_format(long timestamp_in_millis)
    {
        try
        {
            return MainActivity.df_date_only.format(new Date(timestamp_in_millis));
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return "_Datetime_ERROR_";
        }
    }

    static String seconds_time_format_or_empty(long time_in_seconds)
    {
        try
        {
            return MainActivity.df_seconds_time.format(new Date(time_in_seconds * VALUE_1000));
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return "";
        }
    }

    /**
     * Returns the first num_chars characters of a public key (friend pubkey,
     * group peer pubkey, ...) to show to the user, for example "Name / abc123".
     * <p>
     * ONLY use this for text in the UI. Never use it for lookups, compares
     * or checks: always use the full public key for those.
     * <p>
     * Examples:
     * pubkey_short_for_ui(pubkey, PUBKEY_SHORT_UI_ID_LEN)   -> first 6 chars
     * pubkey_short_for_ui(pubkey, PUBKEY_SHORT_UI_NAME_LEN) -> first 5 chars
     * If the key is shorter than num_chars, the whole key is returned.
     * If the key is null (or num_chars is less than 1), "" is returned.
     */
    static String pubkey_short_for_ui(String pubkey, int num_chars)
    {
        if ((pubkey == null) || (num_chars < 1))
        {
            return "";
        }

        try
        {
            if (pubkey.length() <= num_chars)
            {
                return pubkey;
            }
            return pubkey.substring(0, num_chars);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return "";
        }
    }

    /**
     * Human readable size for the UI, the same on every screen.
     * <p>
     * Rules: 1 KB = 1024 bytes. One decimal below 10, a whole number from 10.
     * A number never has 4 digits: from 1000 on the next unit is used.
     * The decimal sign is always a dot. Units are not translated.
     * <p>
     * Examples: 12 -> "12 B", 2500 -> "2.4 KB", 1048000 -> "1.0 MB",
     * 13212057 -> "13 MB", 1610612736 -> "1.5 GB". Negative -> "0 B".
     * <p>
     * Only for showing to the user, never for storing or parsing.
     */
    static String format_bytes_for_ui(long bytes)
    {
        try
        {
            if (bytes < 0)
            {
                bytes = 0;
            }
            double value = bytes;
            int unit = 0;
            // go to the next unit while the shown number would be 1000 or more
            while ((unit < (BYTES_UI_UNITS.length - 1)) && (shown_number(value, unit) >= BYTES_UI_NEXT_UNIT_FROM))
            {
                value = value / BYTES_UI_UNIT_STEP;
                unit = unit + 1;
            }
            if (unit == 0)
            {
                return bytes + " " + BYTES_UI_UNITS[0];
            }
            if (value < BYTES_UI_ONE_DECIMAL_BELOW)
            {
                return String.format(java.util.Locale.US, "%.1f %s", value, BYTES_UI_UNITS[unit]);
            }
            return Math.round(value) + " " + BYTES_UI_UNITS[unit];
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return bytes + " " + BYTES_UI_UNITS[0];
        }
    }

    /**
     * Human readable speed for the UI, same rules as format_bytes_for_ui(),
     * for example "2.4 MB/s". Negative or not a number -> "0 B/s".
     */
    static String format_bytes_per_second_for_ui(double bytes_per_second)
    {
        if ((Double.isNaN(bytes_per_second)) || (bytes_per_second < 0))
        {
            bytes_per_second = 0;
        }
        return format_bytes_for_ui(Math.round(bytes_per_second)) + "/s";
    }

    /** The number format_bytes_for_ui() would show for this value and unit (after rounding). */
    private static double shown_number(double value, int unit)
    {
        if (unit == 0)
        {
            return value;
        }
        if (value < BYTES_UI_ONE_DECIMAL_BELOW)
        {
            return Math.round(value * BYTES_UI_TENTHS) / BYTES_UI_TENTHS;
        }
        return Math.round(value);
    }
}
