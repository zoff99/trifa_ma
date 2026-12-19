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
import android.view.Menu;
import android.view.MenuItem;
import androidx.appcompat.widget.PopupMenu;

/**
 * Shows the item menu of a contact, conference or group in the main list
 * as a bottom sheet (instead of a small popup menu).
 * <p>
 * The holders still build their PopupMenu exactly as before (which items,
 * which are hidden) and keep their click handler. Only the showing is new:
 * every visible item becomes a row of the sheet, and a tap on a row calls
 * the same click handler. Delete and leave rows are red; they still ask
 * with a dialog before anything is deleted.
 * <p>
 * On top there can be a "Notifications" switch: it replaces the old
 * "really toggle the notifications?" dialog of the bell in the list row.
 */
final class ItemMenuSheet
{
    private static final String TAG = "trifa.ItemMenuSheet";

    private ItemMenuSheet()
    {
    }

    /**
     * title: the name of the contact, conference or group.
     * menu: the menu of the PopupMenu, already filled.
     * on_item: the click handler of the PopupMenu.
     * on_toggle: called when the notification switch is tapped (null: no switch).
     * notifications_on: the state of that switch.
     */
    static void show(Context context, String title, Menu menu, final PopupMenu.OnMenuItemClickListener on_item,
                     boolean notifications_on, TrifaSheet.OnToggle on_toggle)
    {
        try
        {
            final TrifaSheet sheet = TrifaSheet.create(context, title, null);
            if (on_toggle != null)
            {
                sheet.toggle(R.drawable.info_ic_bell, R.string.info_notifications, notifications_on, on_toggle);
            }
            for (int i = 0; i < menu.size(); i++)
            {
                final MenuItem item = menu.getItem(i);
                add_row(sheet, item, on_item);
            }
            sheet.show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** One menu item as one row. Hidden items and the "---" lines are left out. */
    private static void add_row(TrifaSheet sheet, final MenuItem item, final PopupMenu.OnMenuItemClickListener on_item)
    {
        if (!item.isVisible())
        {
            return;
        }
        final int id = item.getItemId();
        if ((id == R.id.item_dummy01) || (id == R.id.item_dummy02))
        {
            // the "   ---   " separator lines of the old popup menu
            return;
        }
        final String label = String.valueOf(item.getTitle());
        final Runnable action = new Runnable()
        {
            @Override
            public void run()
            {
                on_item.onMenuItemClick(item);
            }
        };
        if (is_red(id))
        {
            sheet.danger(icon_for(id), label, action);
        }
        else
        {
            sheet.action(icon_for(id), label, action);
        }
    }

    /** Delete and leave are shown in red. */
    private static boolean is_red(int id)
    {
        return (id == R.id.item_delete) || (id == R.id.item_delete_messages_files) || (id == R.id.item_leave);
    }

    /** The icon of a row. */
    private static int icon_for(int id)
    {
        if (id == R.id.item_info)
        {
            return R.drawable.chat_ic_info;
        }
        if (id == R.id.item_create_conference)
        {
            return R.drawable.chat_ic_group;
        }
        if (id == R.id.item_create_av_conference)
        {
            return R.drawable.chat_ic_mic;
        }
        if (id == R.id.item_add_toxproxy)
        {
            return R.drawable.chat_ic_new_peer;
        }
        if (id == R.id.item_leave)
        {
            return R.drawable.sheet_ic_leave;
        }
        if ((id == R.id.item_delete) || (id == R.id.item_delete_messages_files))
        {
            return R.drawable.chat_ic_delete;
        }
        return R.drawable.chat_ic_more;
    }
}
