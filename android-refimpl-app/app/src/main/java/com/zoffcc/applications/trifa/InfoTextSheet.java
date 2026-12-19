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

/**
 * A bottom sheet with a title, a long text (for example all database fields
 * of a message, for developers) and a "Copy all" row. Looks like the message
 * Info sheet; replaces the old info dialogs with OK and Cancel.
 */
final class InfoTextSheet
{
    private InfoTextSheet()
    {
    }

    /** title: string resource of the title. text: the long text. Never throws. */
    static void show(final Context c, int title, final String text)
    {
        try
        {
            show(c, c.getString(title), text);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** title: the title text (for example a file name). text: the long text. Never throws. */
    static void show(final Context c, String title, final String text)
    {
        try
        {
            final TrifaSheet sheet = TrifaSheet.create(c, title, null);
            sheet.text_block(text);
            sheet.action(R.drawable.chat_ic_copy, R.string.imageviewer_copy_all, new Runnable()
            {
                @Override
                public void run()
                {
                    ChatMessageSheet.copy_text(c, text);
                }
            });
            sheet.expanded();
            sheet.show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
