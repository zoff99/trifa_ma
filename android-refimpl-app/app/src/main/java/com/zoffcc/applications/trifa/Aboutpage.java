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

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_GITHUB_REPO_URL;

/**
 * The about page: app icon, name and version, and rows with links and more information.
 */
public class Aboutpage extends AppCompatActivity
{
    private static final String TAG = "trifa.Aboutpage";

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        try
        {
            setContentView(R.layout.activity_about);
            HelperStatusBar.set_status_bar_color(this, R.color.info_header);
            setSupportActionBar((Toolbar) findViewById(R.id.toolbar));
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(R.string.title_activity_aboutpage);

            final TextView version = findViewById(R.id.about_version);
            version.setText(getString(R.string.about_version_fmt, MainActivity.versionName));

            add_first_card();
            add_second_card();
        }
        catch (Exception e)
        {
            Log.i(TAG, "onCreate:EE:" + e.getMessage());
        }
    }

    private void add_first_card()
    {
        final LinearLayout card = findViewById(R.id.about_links_card);
        AboutRow.add(card, R.drawable.about_ic_what_is_tox, getString(R.string.Aboutpage_6),
                     getString(R.string.about_tox_text), R.drawable.about_ic_next, new Runnable()
        {
            @Override
            public void run()
            {
                startActivity(new Intent(Aboutpage.this, AboutToxActivity.class));
            }
        });
        // these two open a page in the browser
        AboutRow.add_link(card, R.drawable.about_ic_source, getString(R.string.about_source_title),
                          getString(R.string.about_source_text), TRIFA_GITHUB_REPO_URL);
        AboutRow.add_link(card, R.drawable.about_ic_report, getString(R.string.about_report_title),
                          getString(R.string.about_report_text), GithubIssueLink.new_bug_url());
    }

    private void add_second_card()
    {
        final LinearLayout card = findViewById(R.id.about_more_card);
        AboutRow.add(card, R.drawable.about_ic_details, getString(R.string.about_details_title),
                     getString(R.string.about_details_text), R.drawable.about_ic_next, new Runnable()
        {
            @Override
            public void run()
            {
                AboutDetailsSheet.show(Aboutpage.this);
            }
        });
        AboutRow.add(card, R.drawable.about_ic_libraries, getString(R.string.about_libs_title),
                     getString(R.string.about_libs_text), R.drawable.about_ic_next, new Runnable()
        {
            @Override
            public void run()
            {
                startActivity(new Intent(Aboutpage.this, AboutLibrariesActivity.class));
            }
        });
    }

    @Override
    public boolean onSupportNavigateUp()
    {
        finish();
        return true;
    }
}
