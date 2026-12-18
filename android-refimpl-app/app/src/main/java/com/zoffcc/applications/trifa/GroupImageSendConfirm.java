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

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.zoffcc.applications.sorm.GroupDB;

import java.net.URLConnection;
import java.util.ArrayList;
import java.util.List;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.documentfile.provider.DocumentFile;

import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/**
 * Design B confirmation sheet shown before images are sent to an NGC group.
 * It uses the same visual language as the private-peer picker sheet: rounded
 * composer-colored background, drag handle, fixed header, independently
 * scrolling preview list and a fixed action bar.
 *
 * The preview rows load the original image URI through Glide. No separate
 * thumbnail files are created; Glide downsamples into the small preview view.
 * Only rows that are visible in the scroll viewport are loaded, so a batch of
 * 50 or 120 images does not decode every picture at once.
 *
 * One sheet confirms the whole batch. Cancel sends nothing.
 */
final class GroupImageSendConfirm
{

    // ---- named constants (extracted from inline magic numbers) ----


    private static class image_entry
    {
        Uri uri;
        String name;
        long size;
        String mime;
    }

    private GroupImageSendConfirm()
    {
    }

    /**
     * Show the confirmation sheet. The callbacks run on the UI thread.
     * onCancel may be null; onConfirm must not be null.
     */
    static void show(final AppCompatActivity a, final String groupid_local, final List<Uri> uris,
                     final Runnable onConfirm, final Runnable onCancel)
    {
        if ((a == null) || (uris == null) || (uris.isEmpty()) || (onConfirm == null))
        {
            return;
        }

        final Thread t = new Thread()
        {
            @Override
            public void run()
            {
                final List<image_entry> entries = new ArrayList<>();
                long total_size = 0;

                for (Uri uri : uris)
                {
                    if (uri == null)
                    {
                        continue;
                    }

                    final image_entry e = new image_entry();
                    e.uri = uri;

                    try
                    {
                        final DocumentFile df = DocumentFile.fromSingleUri(a, uri);
                        if (df != null)
                        {
                            e.name = df.getName();
                            e.size = df.length();
                        }
                    }
                    catch (Exception ignored)
                    {
                    }

                    if ((e.name == null) || (e.name.length() == 0))
                    {
                        e.name = uri.getLastPathSegment();
                    }
                    if ((e.name == null) || (e.name.length() == 0))
                    {
                        e.name = a.getString(R.string.chat_group_send_unknown_name);
                    }

                    try
                    {
                        e.mime = a.getContentResolver().getType(uri);
                    }
                    catch (Exception ignored)
                    {
                    }
                    if ((e.mime == null) || (e.mime.length() == 0))
                    {
                        e.mime = URLConnection.guessContentTypeFromName(e.name);
                    }
                    if (e.mime == null)
                    {
                        e.mime = "";
                    }

                    if (e.size > 0)
                    {
                        total_size = total_size + e.size;
                    }
                    entries.add(e);
                }

                String group_name = groupid_local;
                try
                {
                    final GroupDB g = (GroupDB) orma.selectFromGroupDB().
                            group_identifierEq(groupid_local.toLowerCase()).
                            toList().get(0);
                    if ((g != null) && (g.name != null) && (g.name.length() > 0))
                    {
                        group_name = g.name;
                    }
                }
                catch (Exception ignored)
                {
                }

                final String group_name_f = group_name;
                final long total_size_f = total_size;

                a.runOnUiThread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        if (a.isFinishing() || a.isDestroyed())
                        {
                            return;
                        }
                        show_sheet(a, group_name_f, entries, total_size_f, onConfirm, onCancel);
                    }
                });
            }
        };
        t.start();
    }

    private static void show_sheet(final AppCompatActivity a, final String group_name,
                                   final List<image_entry> entries, final long total_size,
                                   final Runnable onConfirm, final Runnable onCancel)
    {
        final BottomSheetDialog dialog = new BottomSheetDialog(a);
        final LayoutInflater inflater = LayoutInflater.from(a);
        final View content = inflater.inflate(R.layout.group_image_send_sheet, null);
        final LinearLayout list = content.findViewById(R.id.group_image_send_list);
        final ScrollView scroll = content.findViewById(R.id.group_image_send_scroll);
        final TextView hint = content.findViewById(R.id.group_image_send_hint);
        final TextView cancel = content.findViewById(R.id.group_image_send_cancel);
        final TextView send = content.findViewById(R.id.group_image_send_send);

        final int count = entries.size();
        if (count == 1)
        {
            hint.setText(a.getString(R.string.chat_group_send_hint_single, group_name));
            send.setText(R.string.chat_group_send_send_one);
        }
        else
        {
            hint.setText(a.getString(R.string.chat_group_send_hint_multi, count,
                                     human_size(a, total_size), group_name));
            send.setText(a.getString(R.string.chat_group_send_send_all, count));
        }

        final List<View> rows = new ArrayList<>();
        bind_sheet_buttons(a, entries, onConfirm, onCancel, dialog, inflater, content, list, scroll, cancel, send, rows);

        // Load the original image URIs through Glide only when the row is visible.
        final Runnable load_visible = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    final int top = scroll.getScrollY();
                    final int bottom = top + scroll.getHeight();
                    for (int i = 0; i < rows.size(); i++)
                    {
                        final View row = rows.get(i);
                        final Object tag = row.getTag();
                        if ((tag instanceof Boolean) && ((Boolean) tag).booleanValue())
                        {
                            continue;
                        }
                        if (!((row.getBottom() > top) && (row.getTop() < bottom)))
                        {
                            continue;
                        }
                        row.setTag(Boolean.TRUE);
                        final ImageView image = row.findViewById(R.id.gis_image);
                        Glide.with(a).
                                load(entries.get(i).uri).
                                centerCrop().
                                placeholder(R.drawable.chat_ic_ft_image).
                                error(R.drawable.chat_ic_ft_file).
                                into(image);

                    }
                }
                catch (Exception ignored)
                {
                }
            }
        };

        // API 21-safe scroll listener: ViewTreeObserver works on all supported
        // Android versions, unlike ScrollView.setOnScrollChangeListener (API 23).
        // addOnScrollChangedListener needs its own listener type, not Runnable.
        final ViewTreeObserver.OnScrollChangedListener scroll_listener =
                new ViewTreeObserver.OnScrollChangedListener()
                {
                    @Override
                    public void onScrollChanged()
                    {
                        load_visible.run();
                    }
                };
        scroll.getViewTreeObserver().addOnScrollChangedListener(scroll_listener);

        dialog.setOnDismissListener(d ->
        {
            try
            {
                scroll.getViewTreeObserver().removeOnScrollChangedListener(scroll_listener);
                for (View row : rows)
                {
                    final ImageView image = row.findViewById(R.id.gis_image);
                    Glide.with(a).clear(image);
                }
            }
            catch (Exception ignored)
            {
            }
        });

        dialog.show();

        // Cap the preview list at ~55% of the screen so the action bar stays fixed.
        // Run after show() so the views are attached and measured.
        final int max_height = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.55f);
        scroll.post(() ->
        {
            if (list.getHeight() > max_height)
            {
                final ViewGroup.LayoutParams lp = scroll.getLayoutParams();
                lp.height = max_height;
                scroll.setLayoutParams(lp);
            }
            load_visible.run();
        });
    }

    /** Part of show_sheet(): sets up the send and cancel buttons of the sheet. */
    private static void bind_sheet_buttons(final AppCompatActivity a, final List<image_entry> entries, final Runnable onConfirm, final Runnable onCancel, final BottomSheetDialog dialog, final LayoutInflater inflater, final View content, final LinearLayout list, final ScrollView scroll, final TextView cancel, final TextView send, final List<View> rows)
    {
        try
        {
            fill_sheet_image_list(a, entries, dialog, inflater, content, list, scroll, rows);

            final boolean[] handled = new boolean[] { false };

            cancel.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    if (handled[0])
                    {
                        return;
                    }
                    handled[0] = true;
                    dialog.dismiss();
                    if (onCancel != null)
                    {
                        onCancel.run();
                    }
                }
            });

            send.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    if (handled[0])
                    {
                        return;
                    }
                    handled[0] = true;
                    dialog.dismiss();
                    onConfirm.run();
                }
            });

            dialog.setOnCancelListener(d ->
            {
                if (!handled[0])
                {
                    handled[0] = true;
                    if (onCancel != null)
                    {
                        onCancel.run();
                    }
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of show_sheet(): fills the list of images and their sizes. */
    private static void fill_sheet_image_list(final AppCompatActivity a, final List<image_entry> entries, final BottomSheetDialog dialog, final LayoutInflater inflater, final View content, final LinearLayout list, final ScrollView scroll, final List<View> rows)
    {
        try
        {
            for (final image_entry e : entries)
            {
                final View row = inflater.inflate(R.layout.group_image_send_row, list, false);
                final TextView name = row.findViewById(R.id.gis_name);
                final TextView meta = row.findViewById(R.id.gis_meta);

                name.setText(e.name);
                name.setTextColor(ChatUI.color(a, R.color.chat_text));

                String meta_text = human_size(a, e.size);
                if ((e.mime != null) && (e.mime.length() > 0))
                {
                    meta_text = meta_text + " \u00B7 " + e.mime;
                }
                meta.setText(meta_text);
                meta.setTextColor(ChatUI.metadataColor(a));

                list.addView(row);
                rows.add(row);
            }

            dialog.setContentView(content);
            final View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null)
            {
                sheet.setBackground(ContextCompat.getDrawable(a, R.drawable.group_private_sheet_bg));
                final BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(sheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }

            // Keep the list scrolling inside the sheet, exactly like the peer picker.
            ViewCompat.setNestedScrollingEnabled(scroll, false);
            scroll.setOnTouchListener(new View.OnTouchListener()
            {
                @Override
                public boolean onTouch(View v, MotionEvent event)
                {
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    return false;
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private static String human_size(final AppCompatActivity a, final long bytes)
    {
        if (bytes < 1)
        {
            return a.getString(R.string.chat_group_send_unknown_size);
        }
        // the same size text as everywhere else in the app
        return HelperGeneric.format_bytes_for_ui(bytes);
    }
}
