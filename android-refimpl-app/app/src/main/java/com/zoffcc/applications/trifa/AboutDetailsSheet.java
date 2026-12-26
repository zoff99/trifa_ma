/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2026 Zoff <zoff@zoff.cc>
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
import android.os.Build;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import androidx.core.content.ContextCompat;

import static com.zoffcc.applications.trifa.HelperGeneric.get_trifa_build_str;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_GITHUB_REPO_URL;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_JNI_GITHUB_REPO_URL;

/**
 * The technical details of the about page: versions, commits and the phone. For bug reports.
 */
final class AboutDetailsSheet
{
    private static final String TAG = "trifa.AboutDetailsSheet";

    private static final String TOXCORE_GITHUB_REPO_URL = "https://github.com/zoff99/c-toxcore";
    private static final String COMMIT_PATH = "/commit/";
    private static final int COMMIT_SHOW_CHARS = 8;
    private static final String UNKNOWN = "??";
    // use this as url, when the value is not a link
    private static final String NO_LINK = null;

    private AboutDetailsSheet()
    {
    }

    static void show(final Context context)
    {
        try
        {
            final BottomSheetDialog dialog = new BottomSheetDialog(context);
            final View content = LayoutInflater.from(context).inflate(R.layout.about_details_sheet, null);
            fill(context, content);
            dialog.setContentView(content);
            dialog.show();
            ChatMessageSheet.make_sheet_background_transparent(content);
        }
        catch (Exception e)
        {
            Log.i(TAG, "show:EE:" + e.getMessage());
        }
    }

    private static void fill(final Context context, final View content)
    {
        final String app_commit = BuildConfig.GitHash;
        final String jni_commit = jni_commit();
        final String toxcore_commit = toxcore_commit();

        final LinearLayout rows = content.findViewById(R.id.about_details_rows);
        add_row(rows, R.string.about_label_version, MainActivity.versionName, NO_LINK);
        add_row(rows, R.string.about_label_build_type, BuildConfig.BUILD_TYPE, NO_LINK);
        add_row(rows, R.string.about_label_commit_app, short_commit(app_commit),
                TRIFA_GITHUB_REPO_URL + COMMIT_PATH + app_commit);
        add_row(rows, R.string.about_label_commit_jni, short_commit(jni_commit),
                TRIFA_JNI_GITHUB_REPO_URL + COMMIT_PATH + jni_commit);
        add_row(rows, R.string.about_label_commit_toxcore, short_commit(toxcore_commit),
                TOXCORE_GITHUB_REPO_URL + COMMIT_PATH + toxcore_commit);
        add_row(rows, R.string.about_label_android,
                context.getString(R.string.about_android_api_fmt, Build.VERSION.SDK_INT), NO_LINK);
        add_row(rows, R.string.about_label_processor, cpu_abi(), NO_LINK);

        content.findViewById(R.id.about_details_copy).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                ClipboardHelper.copy_text(context, text_for_bug_report());
            }
        });
    }

    private static void add_row(final LinearLayout rows, final int label, final String value, final String url)
    {
        final Context context = rows.getContext();
        final View row = LayoutInflater.from(context).inflate(R.layout.about_details_row, rows, false);
        final TextView value_view = row.findViewById(R.id.about_details_value);
        ((TextView) row.findViewById(R.id.about_details_label)).setText(label);
        value_view.setText(value);

        if (url != NO_LINK)
        {
            value_view.setTextColor(ContextCompat.getColor(context, R.color.info_accent));
            row.findViewById(R.id.about_details_link_icon).setVisibility(View.VISIBLE);
            row.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    AboutRow.open_url(context, url);
                }
            });
        }
        rows.addView(row);
    }

    /** Always in English, so that everybody can read the bug report. */
    private static String text_for_bug_report()
    {
        return "Version: " + MainActivity.versionName + "\n" +
               "Build: " + get_trifa_build_str() + "\n" +
               "BuildType: " + BuildConfig.BUILD_TYPE + "\n" +
               "TRIfA commit hash: " + BuildConfig.GitHash + "\n" +
               "JNI commit hash: " + jni_commit() + "\n" +
               "c-toxcore commit hash: " + toxcore_commit() + "\n" +
               "Android API Level: " + Build.VERSION.SDK_INT + "\n" +
               "CPU ABI: " + cpu_abi();
    }

    private static String short_commit(final String commit)
    {
        if (commit.length() > COMMIT_SHOW_CHARS)
        {
            return commit.substring(0, COMMIT_SHOW_CHARS);
        }
        return commit;
    }

    private static String jni_commit()
    {
        final String commit = MainActivity.getNativeLibGITHASH();
        if (commit == null)
        {
            return UNKNOWN;
        }
        return commit;
    }

    private static String toxcore_commit()
    {
        final String commit = MainActivity.getNativeLibTOXGITHASH();
        if (commit == null)
        {
            return UNKNOWN;
        }
        return commit;
    }

    private static String cpu_abi()
    {
        try
        {
            return Build.SUPPORTED_ABIS[0];
        }
        catch (Exception e)
        {
            return UNKNOWN;
        }
    }
}
