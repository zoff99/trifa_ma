package com.zoffcc.applications.trifa;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Helpers for hex strings, byte buffers and UTF-8 text in byte buffers.
 * <p>
 * Moved out of HelperGeneric to keep that class smaller.
 */
public class ByteHex
{
    private static final String TAG = "trifa.ByteHex";

    private static final int HEX_BASE = 16;
    private static final int CHAR_0 = 48;
    private static final int CHAR_9 = 57;
    private static final int CHAR_A_UP = 65;
    private static final int HEX_A_VAL = 10;
    private static final int CHAR_A_LOW = 97;

    public static byte[] bytebuffer_to_bytearray(ByteBuffer in)
    {
        byte[] out = new byte[in.limit()];
        in.rewind();
        in.get(out);
        return out;
    }

    public static int two_hex_bytes_to_dec_int(byte b1, byte b2)
    {
        int res = 0;
        // ascii:0 .. 9 -> byte:48 ..  57
        // ascii:A .. F -> byte:65 ..  70
        // ascii:a .. f -> byte:97 .. 102
        if (CHAR_0 <= b1 && b1 <= CHAR_9)
        {
            res = b1 - CHAR_0;
        }
        else if ('A' <= b1 && b1 <= 'F')
        {
            res = b1 - CHAR_A_UP + HEX_A_VAL;
        }
        else if ('a' <= b1 && b1 <= 'f')
        {
            res = b1 - CHAR_A_LOW + HEX_A_VAL;
        }

        if (CHAR_0 <= b2 && b2 <= CHAR_9)
        {
            res = res + ((b2 - CHAR_0) * HEX_BASE);
        }
        else if ('A' <= b2 && b2 <= 'F')
        {
            res = res + ((b2 - CHAR_A_UP + HEX_A_VAL) * HEX_BASE);
        }
        else if ('a' <= b2 && b2 <= 'f')
        {
            res = res + ((b2 - CHAR_A_LOW + HEX_A_VAL) * HEX_BASE);
        }

        return res;
    }

    public static String utf8_string_from_bytes_with_padding(final ByteBuffer buf, final int max_bytes_output,
                                                             final String default_str)
    {
        String ret = default_str;
        try
        {
            byte[] byte_buf = new byte[max_bytes_output];
            Arrays.fill(byte_buf, (byte)0x0);
            buf.rewind();
            buf.get(byte_buf);

            int start_index = 0;
            int end_index = max_bytes_output - 1;
            for(int j=0;j<max_bytes_output;j++)
            {
                if (byte_buf[j] == 0)
                {
                    start_index = j+1;
                }
                else
                {
                    break;
                }
            }

            for(int j=(max_bytes_output-1);j>=0;j--)
            {
                if (byte_buf[j] == 0)
                {
                    end_index = j;
                }
                else
                {
                    break;
                }
            }

            byte[] byte_buf_stripped = Arrays.copyOfRange(byte_buf, start_index,end_index);
            ret = new String(byte_buf_stripped, StandardCharsets.UTF_8);
        }
        catch(Exception e)
        {
            e.printStackTrace();
        }
        return ret;
    }

    public static String fourbytes_of_long_to_hex(final long in)
    {
        return String.format("%08x", in);
    }

    public static String trim_to_utf8_length_bytes(String input_string, final int max_length_in_bytes)
    {
        try
        {
            do
            {
                byte[] valueInBytes = null;
                valueInBytes = input_string.getBytes(StandardCharsets.UTF_8);

                if (valueInBytes.length > max_length_in_bytes)
                {
                    input_string = input_string.substring(0, input_string.length() - 1);
                }
                else
                {
                    return input_string;
                }
            }
            while (input_string.length() > 0);
        }
        catch (Exception e)
        {
        }

        return null;
    }

    static String filter_out_non_hex_chars(final String in)
    {
        if (in == null)
        {
            // string is null
            return null;
        }

        final String out = in.toUpperCase().replaceAll("[^0-9A-F]", "");
        return out;
    }
}
