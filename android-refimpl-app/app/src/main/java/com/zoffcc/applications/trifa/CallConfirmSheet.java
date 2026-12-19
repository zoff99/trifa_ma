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
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

/**
 * A bottom sheet that asks before a call starts (or before the own video
 * is sent to a group): big icon, title, a short text, the main button and
 * Cancel. Only the main button starts it; Cancel, a swipe down or a tap
 * outside does nothing.
 */
final class CallConfirmSheet
{
    private static final String TAG = "trifa.CallConfirmSheet";

    private CallConfirmSheet()
    {
    }

    /**
     * icon: drawable of the big icon. title, message: the texts.
     * button_label: text of the main button. on_start: runs after a tap on it.
     * Returns false if the sheet could not be shown (then the caller decides).
     */
    static boolean show(Context context, int icon, String title, String message, String button_label,
                        final Runnable on_start)
    {
        try
        {
            final BottomSheetDialog dialog = new BottomSheetDialog(context);
            final View content = LayoutInflater.from(context).inflate(R.layout.call_confirm_sheet, null);
            ((ImageView) content.findViewById(R.id.call_sheet_icon)).setImageResource(icon);
            ((TextView) content.findViewById(R.id.call_sheet_title)).setText(title);
            ((TextView) content.findViewById(R.id.call_sheet_message)).setText(message);
            final Button start = content.findViewById(R.id.call_sheet_start);
            start.setText(button_label);
            start.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    dialog.dismiss();
                    try
                    {
                        on_start.run();
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
            });
            content.findViewById(R.id.call_sheet_cancel).setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    dialog.dismiss();
                }
            });
            dialog.setContentView(content);
            dialog.show();
            ChatMessageSheet.make_sheet_background_transparent(content);
            return true;
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return false;
        }
    }
}
