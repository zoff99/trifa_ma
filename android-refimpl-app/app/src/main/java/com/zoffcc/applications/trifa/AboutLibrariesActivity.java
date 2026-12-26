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

import android.os.Bundle;
import android.util.Log;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

/**
 * The list of libraries used in the app. A tap on one opens its page on github.
 */
public class AboutLibrariesActivity extends AppCompatActivity
{
    private static final String TAG = "trifa.AboutLibsActy";

    private static final String GITHUB_URL = "https://github.com/";
    private static final String OWNER_SEPARATOR = "/";
    private static final int NAME = 0;
    private static final int REPOSITORY = 1;

    // { name to show, owner/repository on github }
    // when a library is added to or removed from build.gradle, change this list too
    private static final String[][] LIBRARIES = {
            {"android-about-page", "medyo/android-about-page"},
            {"Android-Iconics", "mikepenz/Android-Iconics"},
            {"android-filepicker", "Angads25/android-filepicker"},
            {"AndroidJDBC", "zoff99/pkgs_zoffccAndroidJDBC"},
            {"AndroidSwipeLayout", "daimajia/AndroidSwipeLayout"},
            {"AutoLinkTextView (armcha)", "zoff99/pkgs_armchaAutoLinkTextView"},
            {"CircleImageView", "hdodenhof/CircleImageView"},
            {"DiscreteSlider", "lawloretienne/DiscreteSlider"},
            {"Emoji", "vanniktech/Emoji"},
            {"FastScroll", "L4Digital/FastScroll"},
            {"Glide", "bumptech/glide"},
            {"Gson", "google/gson"},
            {"IOCipher (guardianproject)", "zoff99/pkgs_guardianprojectIOCipher"},
            {"lingver", "YarikSOffice/lingver"},
            {"MaterialDrawer", "mikepenz/MaterialDrawer"},
            {"NetCipher", "guardianproject/NetCipher"},
            {"NumberProgressBar", "daimajia/NumberProgressBar"},
            {"OkHttp", "square/okhttp"},
            {"PatternLock", "zhanghai/PatternLock"},
            {"PermissionsDispatcher (hotchemi)", "zoff99/pkgs_hotchemiPermissionsdispatcher"},
            {"RxAndroidAudio", "Piasy/RxAndroidAudio"},
            {"ToxAndroidRefImpl", "zoff99/pkgs_ToxAndroidRefImpl"},
            {"zip4j", "srikanth-lingala/zip4j"},
            {"ZXing", "zxing/zxing"},
    };

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        try
        {
            setContentView(R.layout.activity_about_libraries);
            HelperStatusBar.set_status_bar_color(this, R.color.info_header);
            setSupportActionBar((Toolbar) findViewById(R.id.toolbar));
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(R.string.about_libs_title);

            final LinearLayout card = findViewById(R.id.about_libraries_card);
            for (String[] library : LIBRARIES)
            {
                final String owner = library[REPOSITORY].split(OWNER_SEPARATOR)[0];
                AboutRow.add_link(card, AboutRow.NO_ICON, library[NAME], owner, GITHUB_URL + library[REPOSITORY]);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "onCreate:EE:" + e.getMessage());
        }
    }

    @Override
    public boolean onSupportNavigateUp()
    {
        finish();
        return true;
    }
}
