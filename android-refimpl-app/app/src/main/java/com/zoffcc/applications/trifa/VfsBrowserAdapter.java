/*
 * VFS browser (encrypted storage browser).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.l4digital.fastscroll.FastScroller;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * List adapter of the VFS browser. Used for the folder list and for the
 * flat lists (largest files, search results). The selection is not owned
 * here: the activity passes in the set of selected paths.
 */
final class VfsBrowserAdapter extends RecyclerView.Adapter<VfsBrowserAdapter.Holder> implements FastScroller.SectionIndexer
{
    // the tile background is the kind color with this alpha (0 - 255)
    private static final int TILE_BG_ALPHA = 0x2A;
    private static final float TILE_CORNER_DP = 10f;
    private static final String SECTION_TEXT_FOLDERS = "\u25A0";
    private static final String SECTION_TEXT_OTHER = "#";

    interface Listener
    {
        void on_entry_click(VfsEntry entry);

        void on_entry_long_click(VfsEntry entry);
    }

    private final Context context;
    private final Listener listener;
    private final Set<String> selected_paths;
    private final int selectable_background_res;

    private List<VfsEntry> items = new ArrayList<>();
    // true: flat list (size on the right, folder name in the second line)
    private boolean flat_mode = false;
    // true: thin size bar below each row (largest files list)
    private boolean show_size_bars = false;
    // VfsSort.BY_*: decides the text of the fast scroll bubble
    private int section_mode = VfsSort.BY_NAME;
    private long max_size = 0L;

    VfsBrowserAdapter(Context context, Set<String> selected_paths, Listener listener)
    {
        this.context = context;
        this.selected_paths = selected_paths;
        this.listener = listener;

        final TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        this.selectable_background_res = value.resourceId;
    }

    void set_items(List<VfsEntry> new_items, boolean flat_mode, boolean show_size_bars, int section_mode)
    {
        this.items = new_items;
        this.flat_mode = flat_mode;
        this.show_size_bars = show_size_bars;
        this.section_mode = section_mode;

        long biggest = 0L;
        for (VfsEntry e : new_items)
        {
            if (e.size > biggest)
            {
                biggest = e.size;
            }
        }
        this.max_size = biggest;
        notifyDataSetChanged();
    }

    List<VfsEntry> get_items()
    {
        return items;
    }

    /**
     * Redraw all rows, e.g. after the selection changed.
     */
    void refresh_rows()
    {
        notifyDataSetChanged();
    }

    static int kind_color(Context context, int kind)
    {
        switch (kind)
        {
            case VfsEntry.KIND_FOLDER:
                return ContextCompat.getColor(context, R.color.vfs_kind_folder);
            case VfsEntry.KIND_VIDEO:
                return ContextCompat.getColor(context, R.color.vfs_kind_video);
            case VfsEntry.KIND_IMAGE:
                return ContextCompat.getColor(context, R.color.vfs_kind_image);
            case VfsEntry.KIND_AUDIO:
                return ContextCompat.getColor(context, R.color.vfs_kind_audio);
            case VfsEntry.KIND_DOC:
                return ContextCompat.getColor(context, R.color.vfs_kind_doc);
            default:
                return ContextCompat.getColor(context, R.color.vfs_kind_other);
        }
    }

    static final class Holder extends RecyclerView.ViewHolder
    {
        final View root;
        final TextView tile_text;
        final View tile_icon;
        final View tile_check;
        final TextView name;
        final TextView meta;
        final View bar_track;
        final View bar_fill;
        final TextView right_text;

        Holder(View view)
        {
            super(view);
            root = view.findViewById(R.id.vfs_row_root);
            tile_text = view.findViewById(R.id.vfs_tile_text);
            tile_icon = view.findViewById(R.id.vfs_tile_icon);
            tile_check = view.findViewById(R.id.vfs_tile_check);
            name = view.findViewById(R.id.vfs_name);
            meta = view.findViewById(R.id.vfs_meta);
            bar_track = view.findViewById(R.id.vfs_bar_track);
            bar_fill = view.findViewById(R.id.vfs_bar_fill);
            right_text = view.findViewById(R.id.vfs_right_text);
        }
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int view_type)
    {
        final View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.vfs_row, parent, false);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final Holder holder, int position)
    {
        try
        {
            final VfsEntry entry = items.get(position);
            bind_tile(holder, entry);
            bind_texts(holder, entry);
            bind_size_bar(holder, entry);
            bind_selection(holder, entry);

            holder.itemView.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    final int pos = holder.getBindingAdapterPosition();
                    if ((pos != RecyclerView.NO_POSITION) && (pos < items.size()))
                    {
                        listener.on_entry_click(items.get(pos));
                    }
                }
            });
            holder.itemView.setOnLongClickListener(new View.OnLongClickListener()
            {
                @Override
                public boolean onLongClick(View v)
                {
                    final int pos = holder.getBindingAdapterPosition();
                    if ((pos != RecyclerView.NO_POSITION) && (pos < items.size()))
                    {
                        listener.on_entry_long_click(items.get(pos));
                    }
                    return true;
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void bind_tile(Holder holder, VfsEntry entry)
    {
        final int color = kind_color(context, entry.kind);

        final GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(TILE_CORNER_DP * context.getResources().getDisplayMetrics().density);
        background.setColor((color & 0x00FFFFFF) | (TILE_BG_ALPHA << 24));
        holder.tile_text.setBackground(background);

        if (entry.is_dir)
        {
            holder.tile_text.setText("");
            holder.tile_icon.setVisibility(View.VISIBLE);
        }
        else
        {
            holder.tile_text.setText(VfsFormat.tile_text(entry.name, entry.kind));
            holder.tile_text.setTextColor(color);
            holder.tile_icon.setVisibility(View.GONE);
        }
    }

    private void bind_texts(Holder holder, VfsEntry entry)
    {
        holder.name.setText(entry.display_name);

        final String date = VfsFormat.format_date(entry.mtime);
        if (flat_mode)
        {
            holder.meta.setText(join_with_dot(entry.parent_label, date));
            holder.right_text.setText(VfsFormat.format_size(entry.size));
        }
        else if (entry.is_dir)
        {
            holder.meta.setText(context.getString(R.string.vfs_row_folder));
            holder.right_text.setText(date);
        }
        else
        {
            holder.meta.setText(join_with_dot(VfsFormat.format_size(entry.size), date));
            holder.right_text.setText("");
        }
    }

    private static String join_with_dot(String first, String second)
    {
        if ((second == null) || (second.length() == 0))
        {
            return first;
        }
        if ((first == null) || (first.length() == 0))
        {
            return second;
        }
        return first + " \u2022 " + second;
    }

    private void bind_size_bar(Holder holder, VfsEntry entry)
    {
        if (!show_size_bars)
        {
            holder.bar_track.setVisibility(View.GONE);
            return;
        }

        holder.bar_track.setVisibility(View.VISIBLE);
        holder.bar_fill.setBackgroundColor(kind_color(context, entry.kind));

        // the bar width is set after the row has its width
        final long size = entry.size;
        final long biggest = max_size;
        holder.bar_track.post(new Runnable()
        {
            @Override
            public void run()
            {
                int percent = 0;
                if (biggest > 0L)
                {
                    percent = (int) ((size * 100L) / biggest);
                }
                final ViewGroup.LayoutParams lp = holder.bar_fill.getLayoutParams();
                lp.width = (holder.bar_track.getWidth() * percent) / 100;
                holder.bar_fill.setLayoutParams(lp);
            }
        });
    }

    private void bind_selection(Holder holder, VfsEntry entry)
    {
        if (selected_paths.contains(entry.path))
        {
            holder.root.setBackgroundColor(ContextCompat.getColor(context, R.color.main_list_selected_tint));
            holder.tile_check.setVisibility(View.VISIBLE);
        }
        else
        {
            holder.root.setBackgroundResource(selectable_background_res);
            holder.tile_check.setVisibility(View.GONE);
        }
    }

    @Override
    public int getItemCount()
    {
        return items.size();
    }

    @Override
    public CharSequence getSectionText(int position)
    {
        try
        {
            final VfsEntry entry = items.get(position);

            if (section_mode == VfsSort.BY_SIZE)
            {
                if (entry.is_dir)
                {
                    return SECTION_TEXT_FOLDERS;
                }
                return VfsFormat.format_size(entry.size);
            }
            if (section_mode == VfsSort.BY_DATE)
            {
                if (entry.is_dir)
                {
                    return SECTION_TEXT_FOLDERS;
                }
                return VfsFormat.format_month(entry.mtime);
            }

            if (entry.display_name.length() == 0)
            {
                return SECTION_TEXT_OTHER;
            }
            final String first = entry.display_name.substring(0, 1).toUpperCase(Locale.getDefault());
            if (Character.isLetterOrDigit(first.charAt(0)))
            {
                return first;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return SECTION_TEXT_OTHER;
    }
}
