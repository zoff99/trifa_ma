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
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

/**
 * The page "What is Tox?". It explains Tox in a few sentences and works without internet.
 */
public class AboutToxActivity extends AppCompatActivity
{
    private static final String TAG = "trifa.AboutToxActy";

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        try
        {
            setContentView(R.layout.activity_about_tox);
            HelperStatusBar.set_status_bar_color(this, R.color.info_header);
            setSupportActionBar((Toolbar) findViewById(R.id.toolbar));
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(R.string.Aboutpage_6);

            add_facts();
            add_notes();
        }
        catch (Exception e)
        {
            Log.i(TAG, "onCreate:EE:" + e.getMessage());
        }
    }

    private void add_facts()
    {
        final LinearLayout facts = findViewById(R.id.about_tox_facts);
        add_item(facts, R.layout.about_tox_fact, R.drawable.about_ic_no_account,
                 R.string.about_tox_account_title, R.string.about_tox_account_text);
        add_item(facts, R.layout.about_tox_fact, R.drawable.about_ic_encrypted,
                 R.string.about_tox_encrypted_title, R.string.about_tox_encrypted_text);
        add_item(facts, R.layout.about_tox_fact, R.drawable.about_ic_no_server,
                 R.string.about_tox_server_title, R.string.about_tox_server_text);
    }

    private void add_notes()
    {
        final LinearLayout notes = findViewById(R.id.about_tox_notes);
        add_item(notes, R.layout.about_tox_note, R.drawable.about_ic_online,
                 R.string.about_tox_online_title, R.string.about_tox_online_text);
        add_item(notes, R.layout.about_tox_note, R.drawable.about_ic_ip,
                 R.string.about_tox_ip_title, R.string.about_tox_ip_text);
    }

    /** Both layouts (fact and note) have the same three view ids. */
    private void add_item(final LinearLayout parent, final int layout, final int icon, final int title,
                          final int text)
    {
        final View item = LayoutInflater.from(this).inflate(layout, parent, false);
        ((ImageView) item.findViewById(R.id.about_tox_icon)).setImageResource(icon);
        ((TextView) item.findViewById(R.id.about_tox_title)).setText(title);
        ((TextView) item.findViewById(R.id.about_tox_text)).setText(text);
        parent.addView(item);
    }

    @Override
    public boolean onSupportNavigateUp()
    {
        finish();
        return true;
    }
}
