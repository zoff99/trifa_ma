/*
 * Original conversation UI for TRIfA.
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute it and/or modify it
 * under the terms of the GNU General Public License, version 2 or (at your
 * option) any later version. Distributed without ANY WARRANTY.
 */
package com.zoffcc.applications.trifa;

import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * Shared binding helpers for the incoming file-transfer card
 * (message_list_ft_incoming_compact.xml).
 *
 * This is the receiving-side twin of {@link ChatFtOutgoingCard}. The card has
 * one file row (icon tile + name + size) and a status area below it. Which
 * parts of the status area are visible depends on the transfer state:
 *
 *   STATE_ACCEPT   -> "Accept this file?" hint + Decline/Accept pill buttons
 *   STATE_PAUSED   -> "Paused" + progress track + small round cancel button
 *   STATE_CANCELED -> dimmed file row, struck name, red "Canceled" label
 *   STATE_RECEIVED -> file row and the time only
 *
 * All methods are static and only touch views, so they are safe to call
 * from any of the incoming file-transfer holders.
 */
final class ChatFtIncomingCard
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final float VALUE_0_55F = 0.55f;

    static final int STATE_ACCEPT = 0;
    static final int STATE_PAUSED = 1;
    static final int STATE_CANCELED = 2;
    static final int STATE_RECEIVED = 3;

    private ChatFtIncomingCard()
    {
    }

    /**
     * Shows exactly the widgets that belong to the given state and hides
     * everything else. Also applies the dimmed/struck look for canceled
     * transfers and restores the normal look for all other states.
     *
     * For STATE_RECEIVED the caller still decides whether to show the audio
     * player or the large picture; this method only keeps the time row.
     */
    static void show_state(View itemView, int state)
    {
        try
        {
            // file row visible, no large picture (a finished image or audio file changes this later)
            ChatFtOutgoingCard.reset_big_content(itemView);
            TextView name = itemView.findViewById(R.id.m_text);
            TextView meta = itemView.findViewById(R.id.ft_file_meta);
            View ask_hint = itemView.findViewById(R.id.ft_ask_hint);
            ViewGroup buttons = itemView.findViewById(R.id.ft_buttons_container);
            ImageView status_icon = itemView.findViewById(R.id.ft_status_icon);
            TextView status = itemView.findViewById(R.id.ft_status);
            show_incoming_state_views(itemView, state, name, meta, ask_hint, buttons, status_icon, status);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of show_state(): shows the views for the state of an incoming file. */
    private static void show_incoming_state_views(final View itemView, final int state, final TextView name, final TextView meta, final View ask_hint, final ViewGroup buttons, final ImageView status_icon, final TextView status) throws Exception
    {
        ProgressBar progress = itemView.findViewById(R.id.ft_progressbar);
        ImageButton cancel_small = itemView.findViewById(R.id.ft_button_cancel);
        ImageView file_icon = itemView.findViewById(R.id.ft_file_icon);
        ImageButton preview = itemView.findViewById(R.id.ft_preview_image);
        View audio_player = itemView.findViewById(R.id.ft_audio_player);
        ViewGroup export_bar = itemView.findViewById(R.id.ft_export_button_container);

        // start from a clean slate
        ask_hint.setVisibility(View.GONE);
        buttons.setVisibility(View.GONE);
        status_icon.setVisibility(View.GONE);
        status.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        cancel_small.setVisibility(View.GONE);
        export_bar.setVisibility(View.GONE);
        audio_player.setVisibility(View.GONE);
        preview.setVisibility(View.GONE);
        preview.setOnTouchListener(null);
        View tile = itemView.findViewById(R.id.ft_preview_container);
        if (tile != null)
        {
            tile.setOnTouchListener(null);
        }
        file_icon.setVisibility(View.VISIBLE);

        // normal (not canceled) look
        name.setPaintFlags(name.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
        name.setAlpha(1f);
        meta.setAlpha(1f);
        file_icon.setAlpha(1f);
        status.setTextColor(ChatUI.metadataColor(itemView.getContext()));

        if (state == STATE_ACCEPT)
        {
            ask_hint.setVisibility(View.VISIBLE);
            buttons.setVisibility(View.VISIBLE);
        }
        else if (state == STATE_PAUSED)
        {
            status_icon.setVisibility(View.VISIBLE);
            status_icon.setImageResource(R.drawable.chat_ic_ft_clock);
            status_icon.setColorFilter(ChatUI.metadataColor(itemView.getContext()));
            status.setVisibility(View.VISIBLE);
            status.setText(R.string.chat_ft_paused);
            progress.setVisibility(View.VISIBLE);
            cancel_small.setVisibility(View.VISIBLE);
        }
        else if (state == STATE_CANCELED)
        {
            status_icon.setVisibility(View.VISIBLE);
            status_icon.setImageResource(R.drawable.chat_ic_ft_ban);
            status_icon.setColorFilter(ChatUI.color(itemView.getContext(), R.color.chat_ft_cancel));
            status.setVisibility(View.VISIBLE);
            status.setText(R.string.chat_ft_canceled);
            status.setTextColor(ChatUI.color(itemView.getContext(), R.color.chat_ft_cancel));

            // dim the file row and strike through the file name
            name.setPaintFlags(name.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            name.setAlpha(VALUE_0_55F);
            meta.setAlpha(VALUE_0_55F);
            file_icon.setAlpha(VALUE_0_55F);
        }
        else if (state == STATE_RECEIVED)
        {
            // No "Received" text, no check mark and no save or share
            // buttons. The status stays visible but empty, so the time
            // is pushed to the right edge.
            status.setVisibility(View.VISIBLE);
            status.setText("");
        }
    }
}
