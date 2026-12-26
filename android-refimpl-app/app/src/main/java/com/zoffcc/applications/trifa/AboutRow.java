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
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The rows on the cards of the about pages.
 */
final class AboutRow
{
    private static final String TAG = "trifa.AboutRow";

    // use this as icon, when the row has no icon on the left
    static final int NO_ICON = 0;
    // use this as text, when the row has only a title
    static final String NO_TEXT = null;

    private AboutRow()
    {
    }

    /** Adds a row. end_icon is the small icon on the right, action runs on a tap. */
    static void add(final LinearLayout card, final int icon, final String title, final String text,
                    final int end_icon, final Runnable action)
    {
        final View row = LayoutInflater.from(card.getContext()).inflate(R.layout.about_row, card, false);

        final ImageView icon_view = row.findViewById(R.id.about_row_icon);
        if (icon == NO_ICON)
        {
            icon_view.setVisibility(View.GONE);
        }
        else
        {
            icon_view.setImageResource(icon);
        }
        ((TextView) row.findViewById(R.id.about_row_title)).setText(title);
        final TextView text_view = row.findViewById(R.id.about_row_text);
        if (text == NO_TEXT)
        {
            text_view.setVisibility(View.GONE);
        }
        else
        {
            text_view.setText(text);
        }
        ((ImageView) row.findViewById(R.id.about_row_end_icon)).setImageResource(end_icon);

        row.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    action.run();
                }
                catch (Exception e)
                {
                    Log.i(TAG, "onClick:EE:" + e.getMessage());
                }
            }
        });

        // the touch effect of the first and last row must not go over the round corners of the card
        card.setClipToOutline(true);
        card.addView(row);
    }

    /** Adds a row that opens a page in the browser. */
    static void add_link(final LinearLayout card, final int icon, final String title, final String text,
                         final String url)
    {
        add(card, icon, title, text, R.drawable.sheet_ic_open, new Runnable()
        {
            @Override
            public void run()
            {
                open_url(card.getContext(), url);
            }
        });
    }

    static void open_url(final Context context, final String url)
    {
        try
        {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        }
        catch (Exception e)
        {
            // for example: there is no browser on this phone
            Log.i(TAG, "open_url:EE:" + e.getMessage());
        }
    }
}
