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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import androidx.core.widget.NestedScrollView;

/**
 * The "Details" part of the message info sheet: all internal fields and flags
 * of a message (like the old message info dialog had), closed at the start.
 * A tap on "Details" opens it. A long press on a row copies its full value,
 * "Copy All" copies everything.
 * Field names are shown as they are in the database, they are not translated.
 */
final class MessageInfoDetails
{
    // values longer than this are shortened on the screen (copy gives the full value)
    // (a time in milliseconds together with its date has exactly this length)
    private static final int VALUE_SHOWN_MAX = 33;
    // characters kept at the start and at the end of a shortened value
    private static final int VALUE_SHOWN_KEEP = 11;
    // name and value together are longer than this: the value goes on the next line
    private static final int ONE_LINE_MAX = 30;
    // readable date and time, the same in every language
    private static final String TIME_FORMAT = "yyyy-MM-dd HH:mm:ss";

    /** One line of the details: a section title (value is null) or a field and its value. */
    static final class Entry
    {
        final String label;
        final String value;

        Entry(final String label, final String value)
        {
            this.label = label;
            this.value = value;
        }

        boolean is_section()
        {
            return (value == null);
        }
    }

    private MessageInfoDetails()
    {
    }

    // ------------------------------------------------------------------
    // the fields of a message
    // ------------------------------------------------------------------

    /** All fields of a 1:1 message, and of its file transfer if it has one. */
    static List<Entry> for_message(final Context c, final com.zoffcc.applications.sorm.Message m)
    {
        final List<Entry> e = new ArrayList<>();

        e.add(section(c, R.string.chat_info_sec_message));
        e.add(new Entry("id", "" + m.id));
        e.add(new Entry("message_id", "" + m.message_id));
        e.add(new Entry("direction", "" + m.direction));
        e.add(new Entry("TRIFA_MESSAGE_TYPE", "" + m.TRIFA_MESSAGE_TYPE));
        e.add(new Entry("TOX_MESSAGE_TYPE", "" + m.TOX_MESSAGE_TYPE));
        e.add(new Entry("msg_version", "" + m.msg_version));
        e.add(new Entry("msg_id_hash", "" + m.msg_id_hash));
        e.add(new Entry("msg_idv3_hash", "" + m.msg_idv3_hash));
        e.add(new Entry("tox_friendpubkey", "" + m.tox_friendpubkey));

        e.add(section(c, R.string.chat_info_sec_times));
        e.add(time_entry("sent_timestamp", m.sent_timestamp));
        e.add(time_entry("rcvd_timestamp", m.rcvd_timestamp));

        e.add(section(c, R.string.chat_info_sec_delivery));
        e.add(new Entry("state", "" + m.state));
        e.add(new Entry("read", "" + m.read));
        e.add(new Entry("is_new", "" + m.is_new));
        e.add(new Entry("msg_at_relay", "" + m.msg_at_relay));
        e.add(new Entry("sent_push", "" + m.sent_push));
        e.add(new Entry("resend_count", "" + m.resend_count));
        e.add(new Entry("send_retries", "" + m.send_retries));

        if ((m.TRIFA_MESSAGE_TYPE == TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_FILE.value) || (m.filetransfer_id != -1))
        {
            e.add(section(c, R.string.chat_info_sec_file));
            e.add(new Entry("ft_outgoing_queued", "" + m.ft_outgoing_queued));
            e.add(new Entry("ft_outgoing_started", "" + m.ft_outgoing_started));
            e.add(new Entry("ft_accepted", "" + m.ft_accepted));
            e.add(new Entry("storage_frame_work", "" + m.storage_frame_work));
            e.add(new Entry("filetransfer_kind", "" + m.filetransfer_kind));
            e.add(new Entry("filetransfer_id", "" + m.filetransfer_id));
            e.add(new Entry("filedb_id", "" + m.filedb_id));
            e.add(new Entry("filename_fullpath", "" + m.filename_fullpath));
            add_filetransfer_row(e, m.filetransfer_id);
        }
        return e;
    }

    /** Part of for_message(): the fields of the file transfer row, if it still exists. */
    private static void add_filetransfer_row(final List<Entry> e, final long filetransfer_id)
    {
        if (filetransfer_id == -1)
        {
            return;
        }
        try
        {
            final com.zoffcc.applications.sorm.Filetransfer f =
                    DBHelperFiletransfer.__db__get_filetransfer_by_id_row(filetransfer_id);
            e.add(new Entry("ft.id", "" + f.id));
            e.add(new Entry("ft.message_id", "" + f.message_id));
            e.add(new Entry("ft.kind", "" + f.kind));
            e.add(new Entry("ft.state", "" + f.state));
            e.add(new Entry("ft.direction", "" + f.direction));
            e.add(new Entry("ft.file_number", "" + f.file_number));
            e.add(new Entry("ft.ft_accepted", "" + f.ft_accepted));
            e.add(new Entry("ft.ft_outgoing_started", "" + f.ft_outgoing_started));
            e.add(new Entry("ft.filesize", "" + f.filesize));
            e.add(new Entry("ft.current_position", "" + f.current_position));
            e.add(new Entry("ft.path_name", "" + f.path_name));
            e.add(new Entry("ft.storage_frame_work", "" + f.storage_frame_work));
        }
        catch (Exception ex)
        {
            // the file transfer row is gone (finished or cancelled transfers are removed)
            e.add(new Entry("ft", "-"));
        }
    }

    /** All fields of a group message. */
    static List<Entry> for_group_message(final Context c, final com.zoffcc.applications.sorm.GroupMessage m)
    {
        final List<Entry> e = new ArrayList<>();

        e.add(section(c, R.string.chat_info_sec_message));
        e.add(new Entry("id", "" + m.id));
        e.add(new Entry("message_id_tox", "" + m.message_id_tox));
        e.add(new Entry("msg_id_hash", "" + m.msg_id_hash));
        e.add(new Entry("group_identifier", "" + m.group_identifier));
        e.add(new Entry("direction", "" + m.direction));
        e.add(new Entry("TRIFA_MESSAGE_TYPE", "" + m.TRIFA_MESSAGE_TYPE));
        e.add(new Entry("TOX_MESSAGE_TYPE", "" + m.TOX_MESSAGE_TYPE));

        e.add(section(c, R.string.chat_info_sec_sender));
        e.add(new Entry("tox_group_peer_pubkey", "" + m.tox_group_peer_pubkey));
        e.add(new Entry("tox_group_peername", "" + m.tox_group_peername));
        e.add(new Entry("tox_group_peer_role", "" + m.tox_group_peer_role));
        e.add(new Entry("private_message", "" + m.private_message));
        e.add(new Entry("sent_privately_to", "" + m.sent_privately_to_tox_group_peer_pubkey));

        e.add(section(c, R.string.chat_info_sec_times));
        e.add(time_entry("sent_timestamp", m.sent_timestamp));
        e.add(time_entry("rcvd_timestamp", m.rcvd_timestamp));

        e.add(section(c, R.string.chat_info_sec_sync));
        e.add(new Entry("read", "" + m.read));
        e.add(new Entry("is_new", "" + m.is_new));
        e.add(new Entry("was_synced", "" + m.was_synced));
        e.add(new Entry("TRIFA_SYNC_TYPE", "" + m.TRIFA_SYNC_TYPE));
        e.add(new Entry("sync_confirmations", "" + m.sync_confirmations));
        e.add(new Entry("syncer_01", "" + m.tox_group_peer_pubkey_syncer_01));
        e.add(time_entry("syncer_01_sent_timestamp", m.tox_group_peer_pubkey_syncer_01_sent_timestamp));
        e.add(new Entry("syncer_02", "" + m.tox_group_peer_pubkey_syncer_02));
        e.add(time_entry("syncer_02_sent_timestamp", m.tox_group_peer_pubkey_syncer_02_sent_timestamp));
        e.add(new Entry("syncer_03", "" + m.tox_group_peer_pubkey_syncer_03));
        e.add(time_entry("syncer_03_sent_timestamp", m.tox_group_peer_pubkey_syncer_03_sent_timestamp));

        if (m.TRIFA_MESSAGE_TYPE == TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_FILE.value)
        {
            e.add(section(c, R.string.chat_info_sec_file));
            e.add(new Entry("path_name", "" + m.path_name));
            e.add(new Entry("file_name", "" + m.file_name));
            e.add(new Entry("filename_fullpath", "" + m.filename_fullpath));
            e.add(new Entry("filesize", "" + m.filesize));
            e.add(new Entry("storage_frame_work", "" + m.storage_frame_work));
        }
        return e;
    }

    private static Entry section(final Context c, final int title)
    {
        return new Entry(c.getString(title), null);
    }

    /** A time in milliseconds: the number, and after it the date and time. */
    private static Entry time_entry(final String label, final long ms)
    {
        if (ms <= 0)
        {
            return new Entry(label, "" + ms);
        }
        return new Entry(label, ms + " " + readable(ms));
    }

    private static String readable(final long ms)
    {
        try
        {
            return new SimpleDateFormat(TIME_FORMAT, Locale.US).format(new Date(ms));
        }
        catch (Exception e)
        {
            return "";
        }
    }

    // ------------------------------------------------------------------
    // the views
    // ------------------------------------------------------------------

    /** Adds the "Details" row and the (closed) details below the rows of the info sheet. */
    static void add(final Context context, final BottomSheetDialog dialog, final LinearLayout rows,
                    final List<Entry> entries)
    {
        try
        {
            final View details = LayoutInflater.from(context).inflate(R.layout.chat_sheet_details, rows, false);
            final View box = details.findViewById(R.id.chat_details_box);
            final ImageView chevron = details.findViewById(R.id.chat_details_chevron);
            final LinearLayout detail_rows = details.findViewById(R.id.chat_details_rows);

            for (Entry e : entries)
            {
                add_entry_view(context, detail_rows, e);
            }

            details.findViewById(R.id.chat_details_toggle).setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    toggle(dialog, box, chevron);
                }
            });

            details.findViewById(R.id.chat_details_copy_all).setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    ChatMessageSheet.copy_text(context, as_text(entries));
                }
            });

            rows.addView(details);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of add(): one section title or one field row. */
    private static void add_entry_view(final Context context, final LinearLayout detail_rows, final Entry e)
    {
        if (e.is_section())
        {
            final TextView title = (TextView) LayoutInflater.from(context).inflate(
                    R.layout.chat_sheet_details_section, detail_rows, false);
            title.setText(e.label);
            detail_rows.addView(title);
            return;
        }

        final String value = shown_value(e.value);
        int row_layout = R.layout.chat_sheet_details_row;
        if ((e.label.length() + value.length()) > ONE_LINE_MAX)
        {
            row_layout = R.layout.chat_sheet_details_row_long;
        }
        final View row = LayoutInflater.from(context).inflate(row_layout, detail_rows, false);
        ((TextView) row.findViewById(R.id.chat_details_label)).setText(e.label);
        ((TextView) row.findViewById(R.id.chat_details_value)).setText(value);
        row.setOnLongClickListener(new View.OnLongClickListener()
        {
            @Override
            public boolean onLongClick(View v)
            {
                // the full value, also when it is shortened on the screen
                ChatMessageSheet.copy_text(context, e.value);
                return true;
            }
        });
        detail_rows.addView(row);
    }

    /** Opens or closes the details. Opening also pulls the sheet up to full height. */
    private static void toggle(final BottomSheetDialog dialog, final View box, final ImageView chevron)
    {
        try
        {
            if (box.getVisibility() == View.VISIBLE)
            {
                box.setVisibility(View.GONE);
                chevron.setImageResource(R.drawable.chat_ic_expand_more);
            }
            else
            {
                box.setVisibility(View.VISIBLE);
                chevron.setImageResource(R.drawable.chat_ic_expand_less);
                dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Long values (hashes, keys, paths) are shortened in the middle on the screen. */
    private static String shown_value(final String value)
    {
        if ((value == null) || (value.length() <= VALUE_SHOWN_MAX))
        {
            return value;
        }
        return value.substring(0, VALUE_SHOWN_KEEP) + "..." + value.substring(value.length() - VALUE_SHOWN_KEEP);
    }

    /** Everything as plain text, for "Copy All". */
    private static String as_text(final List<Entry> entries)
    {
        final StringBuilder sb = new StringBuilder();
        for (Entry e : entries)
        {
            if (e.is_section())
            {
                sb.append("--- ").append(e.label).append(" ---\n");
            }
            else
            {
                sb.append(e.label).append(": ").append(e.value.replace("\n", "  ")).append("\n");
            }
        }
        return sb.toString();
    }

    /**
     * The info sheet in a scroll view: with the details open it is
     * taller than the screen.
     */
    static View scrollable(final Context context, final View content)
    {
        final NestedScrollView scroll = new NestedScrollView(context);
        scroll.addView(content);
        return scroll;
    }
}
