/*
 * VFS browser (encrypted storage browser).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import android.webkit.MimeTypeMap;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Small helpers for the VFS browser: file kind from the file name,
 * and text for sizes and dates.
 */
final class VfsFormat
{
    private static final long BYTES_PER_KB = 1024L;
    private static final long BYTES_PER_MB = 1024L * 1024L;
    private static final long BYTES_PER_GB = 1024L * 1024L * 1024L;

    private static final String DATE_FORMAT_THIS_YEAR = "MMM dd";
    private static final String DATE_FORMAT_OTHER_YEAR = "MMM dd, yyyy";
    private static final String YEAR_FORMAT = "yyyy";
    private static final String MONTH_FORMAT = "MMM yyyy";
    private static final String MIME_TYPE_UNKNOWN = "application/octet-stream";

    private static final String[] EXT_VIDEO = {"mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v"};
    private static final String[] EXT_IMAGE = {"jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "svg"};
    private static final String[] EXT_AUDIO = {"mp3", "m4a", "ogg", "opus", "wav", "aac", "flac", "amr", "3ga"};
    private static final String[] EXT_DOC = {"pdf", "txt", "doc", "docx", "odt", "xls", "xlsx", "ods", "ppt", "pptx", "csv", "md"};

    private VfsFormat()
    {
    }

    /**
     * File kind (VfsEntry.KIND_*) from the extension of the file name.
     */
    static int kind_for_name(String name)
    {
        try
        {
            if (name == null)
            {
                return VfsEntry.KIND_OTHER;
            }
            final int dot = name.lastIndexOf('.');
            if ((dot < 0) || (dot == (name.length() - 1)))
            {
                return VfsEntry.KIND_OTHER;
            }
            final String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);

            if (in_list(EXT_VIDEO, ext))
            {
                return VfsEntry.KIND_VIDEO;
            }
            if (in_list(EXT_IMAGE, ext))
            {
                return VfsEntry.KIND_IMAGE;
            }
            if (in_list(EXT_AUDIO, ext))
            {
                return VfsEntry.KIND_AUDIO;
            }
            if (in_list(EXT_DOC, ext))
            {
                return VfsEntry.KIND_DOC;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return VfsEntry.KIND_OTHER;
    }

    private static boolean in_list(String[] list, String ext)
    {
        for (String item : list)
        {
            if (item.equals(ext))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Short tag shown in the file tile, e.g. "MP4". Empty for folders.
     */
    static String tile_text(String name, int kind)
    {
        if (kind == VfsEntry.KIND_FOLDER)
        {
            return "";
        }
        final int dot = name.lastIndexOf('.');
        if ((dot < 0) || (dot == (name.length() - 1)))
        {
            return "FILE";
        }
        String ext = name.substring(dot + 1).toUpperCase(Locale.ROOT);
        if (ext.length() > 4)
        {
            ext = ext.substring(0, 4);
        }
        return ext;
    }

    /**
     * "842 MB", "2.4 MB", "186 KB", "12 B" (one decimal below 10).
     */
    static String format_size(long bytes)
    {
        if (bytes < 0)
        {
            bytes = 0;
        }
        if (bytes >= BYTES_PER_GB)
        {
            return one_decimal(bytes, BYTES_PER_GB, "GB");
        }
        if (bytes >= BYTES_PER_MB)
        {
            return one_decimal(bytes, BYTES_PER_MB, "MB");
        }
        if (bytes >= BYTES_PER_KB)
        {
            return one_decimal(bytes, BYTES_PER_KB, "KB");
        }
        return bytes + " B";
    }

    private static String one_decimal(long bytes, long unit, String unit_name)
    {
        final double value = ((double) bytes) / ((double) unit);
        if (value >= 10.0)
        {
            return String.format(Locale.US, "%d %s", Math.round(value), unit_name);
        }
        return String.format(Locale.US, "%.1f %s", value, unit_name);
    }

    /**
     * "Dec 14" for this year, "Dec 14, 2025" for older files, "" if unknown.
     */
    static String format_date(long mtime_ms)
    {
        if (mtime_ms <= 0L)
        {
            return "";
        }
        try
        {
            final Date date = new Date(mtime_ms);
            final String year_file = new SimpleDateFormat(YEAR_FORMAT, Locale.US).format(date);
            final String year_now = new SimpleDateFormat(YEAR_FORMAT, Locale.US).format(new Date());
            if (year_file.equals(year_now))
            {
                return new SimpleDateFormat(DATE_FORMAT_THIS_YEAR, Locale.getDefault()).format(date);
            }
            return new SimpleDateFormat(DATE_FORMAT_OTHER_YEAR, Locale.getDefault()).format(date);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return "";
    }

    /**
     * "Dec 2026" for the fast scroll bubble when sorted by date, "" if unknown.
     */
    static String format_month(long mtime_ms)
    {
        if (mtime_ms <= 0L)
        {
            return "";
        }
        try
        {
            return new SimpleDateFormat(MONTH_FORMAT, Locale.getDefault()).format(new Date(mtime_ms));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return "";
    }

    /**
     * MIME type from the file extension, "application/octet-stream" if unknown.
     */
    static String mime_type_for_name(String name)
    {
        try
        {
            final int dot = name.lastIndexOf('.');
            if (dot > 0)
            {
                final String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
                final String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                if (mime != null)
                {
                    return mime;
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return MIME_TYPE_UNKNOWN;
    }
}
