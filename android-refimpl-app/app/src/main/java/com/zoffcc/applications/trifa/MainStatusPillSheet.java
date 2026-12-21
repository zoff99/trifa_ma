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
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import androidx.core.content.ContextCompat;

/**
 * The info sheet of a status pill (tap on a pill in the main list).
 * It says in words what the pill means, lists all states of the pill and
 * marks the state it shows right now.
 */
final class MainStatusPillSheet
{
    // corner radius of the marked row (the state right now), in dp
    private static final float NOW_ROW_RADIUS_DP = 9f;

    private MainStatusPillSheet()
    {
    }

    /** Opens the sheet for one pill (MainStatusPills.KIND_...). */
    static void show(final Context c, final int kind)
    {
        try
        {
            final BottomSheetDialog dialog = new BottomSheetDialog(c);
            final View content = LayoutInflater.from(c).inflate(R.layout.main_pill_sheet, null);
            fill(c, content, kind);
            if (kind == MainStatusPills.KIND_PROXY)
            {
                // a tap on the proxy pill used to open the details of your
                // Toxproxy, now they are one tap further, behind "Details"
                final View details = content.findViewById(R.id.main_pill_sheet_action);
                details.setVisibility(View.VISIBLE);
                details.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        try
                        {
                            dialog.dismiss();
                            OwnRelayInfoDialog.show(c);
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }
                    }
                });
            }
            dialog.setContentView(content);
            dialog.show();
            ChatMessageSheet.make_sheet_background_transparent(content);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Fills the sheet. Also used by the design screenshot tests. */
    static void fill(final Context c, final View content, final int kind)
    {
        final MainStatusPills.Entry[] all = MainStatusPills.states(kind);
        final int now = MainStatusPills.current(kind);
        final MainStatusPills.Entry now_entry = all[now];

        // the header: the pill as it is now, the name of the pill, "Good right now"
        MainStatusPills.draw(content.findViewById(R.id.main_pill_sheet_pill),
                             (ImageView) content.findViewById(R.id.main_pill_sheet_icon), now_entry.icon_res,
                             now_entry.level);
        ((TextView) content.findViewById(R.id.main_pill_sheet_title)).setText(MainStatusPills.title_res(kind));
        final TextView now_view = content.findViewById(R.id.main_pill_sheet_now);
        now_view.setText(c.getString(R.string.main_pill_now_fmt, c.getString(now_entry.name_res)));
        now_view.setTextColor(ContextCompat.getColor(c, MainStatusPills.icon_color(now_entry.level)));

        ((TextView) content.findViewById(R.id.main_pill_sheet_text)).setText(text_res(kind));

        // all states, the state right now is marked
        final LinearLayout levels = content.findViewById(R.id.main_pill_sheet_levels);
        for (int i = 0; i < all.length; i++)
        {
            levels.addView(level_row(c, levels, all[i], i == now));
        }

        final int note = note_res(kind);
        if (note != 0)
        {
            final TextView note_view = content.findViewById(R.id.main_pill_sheet_note);
            note_view.setText(note);
            note_view.setVisibility(View.VISIBLE);
        }
    }

    private static View level_row(final Context c, final LinearLayout parent, final MainStatusPills.Entry entry,
                                  final boolean is_now)
    {
        final View row = LayoutInflater.from(c).inflate(R.layout.main_pill_sheet_level, parent, false);
        MainStatusPills.draw(row.findViewById(R.id.main_pill_level_pill),
                             (ImageView) row.findViewById(R.id.main_pill_level_icon), entry.icon_res, entry.level);
        final TextView name = row.findViewById(R.id.main_pill_level_name);
        final TextView text = row.findViewById(R.id.main_pill_level_text);
        name.setText(entry.name_res);
        if (entry.text_res != 0)
        {
            text.setText(entry.text_res);
        }

        if (is_now)
        {
            // the row of the state right now: in the colors of the pill, and "now"
            final int fg = ContextCompat.getColor(c, MainStatusPills.icon_color(entry.level));
            final GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, NOW_ROW_RADIUS_DP,
                                                                 c.getResources().getDisplayMetrics()));
            background.setColor(ContextCompat.getColor(c, MainStatusPills.background_color(entry.level)));
            row.setBackground(background);
            name.setTextColor(fg);
            text.setTextColor(fg);
            text.setText(R.string.main_pill_now);
        }
        return row;
    }

    private static int text_res(final int kind)
    {
        if (kind == MainStatusPills.KIND_PROXY)
        {
            return R.string.main_pill_proxy_text;
        }
        if (kind == MainStatusPills.KIND_INTERNET)
        {
            return R.string.main_pill_internet_text;
        }
        if (kind == MainStatusPills.KIND_TOX)
        {
            return R.string.main_pill_tox_text;
        }
        if (kind == MainStatusPills.KIND_GROUPS)
        {
            return R.string.main_pill_groups_text;
        }
        return R.string.main_pill_nospam_text;
    }

    private static int note_res(final int kind)
    {
        if (kind == MainStatusPills.KIND_TOX)
        {
            return R.string.main_pill_tox_note;
        }
        if (kind == MainStatusPills.KIND_GROUPS)
        {
            return R.string.main_pill_groups_note;
        }
        return 0;
    }
}
