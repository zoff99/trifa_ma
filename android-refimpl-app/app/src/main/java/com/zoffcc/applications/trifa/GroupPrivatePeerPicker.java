/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2022 Zoff <zoff@zoff.cc>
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

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.amulyakhare.textdrawable.TextDrawable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

import static com.zoffcc.applications.trifa.HelperGroup.tox_group_by_groupid__wrapper;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_get_peerlist;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_connection_status;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_name;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_public_key;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_self_get_public_key;

/**
 * Concept A: bottom sheet that picks the recipient for a private message
 * inside an NGC group chat. Only currently online peers from the live tox
 * peer list are offered (a private message needs a connected peer); no
 * database is read here. Every row carries the peer color from the chat
 * bubble master palette (ChatUI.senderColor), the peer name, its short id
 * and an online status.
 */
final class GroupPrivatePeerPicker
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int PUBKEY_LEN_MIN = 10;
    private static final float EMPTY_TEXT_SP = 14f;
    private static final int EMPTY_PAD_H_DP = 18;
    private static final int EMPTY_PAD_TOP_DP = 12;
    private static final int EMPTY_PAD_BOTTOM_DP = 16;


    interface Callback
    {
        void on_peer_picked(String peer_pubkey, String peer_name);
    }

    private static class peer_entry
    {
        String pubkey;
        String name;
    }

    private GroupPrivatePeerPicker()
    {
    }

    /** Collect the peers on a worker thread, then show the sheet on the UI thread. */
    static void show(final GroupMessageListActivity a, final Callback cb)
    {
        final String groupid_local = GroupMessageListActivity.group_id;
        if ((a == null) || (groupid_local == null) || (groupid_local.equals("-1")))
        {
            return;
        }

        final Thread t = new Thread()
        {
            @Override
            public void run()
            {
                final List<peer_entry> peers = snapshot(groupid_local);
                a.runOnUiThread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        if (a.isFinishing() || a.isDestroyed() || "-1".equals(GroupMessageListActivity.group_id))
                        {
                            return;
                        }
                        show_sheet(a, peers, cb);
                    }
                });
            }
        };
        t.start();
    }

    /**
     * Snapshot of the online group roster for the picker, straight from the
     * live tox peer list. Self is never offered as a private recipient.
     */
    private static List<peer_entry> snapshot(String groupid_local)
    {
        final List<peer_entry> res = new ArrayList<>();
        final long group_num = tox_group_by_groupid__wrapper(groupid_local);
        if (group_num < 0)
        {
            return res;
        }

        String self_pubkey = null;
        try
        {
            self_pubkey = tox_group_self_get_public_key(group_num);
        }
        catch (Exception ignored)
        {
        }

        final Set<String> seen = new HashSet<>();
        try
        {
            final long[] peer_ids = tox_group_get_peerlist(group_num);
            if (peer_ids != null)
            {
                for (long peer_id : peer_ids)
                {
                    try
                    {
                        // only online peers can receive a private message
                        if (tox_group_peer_get_connection_status(group_num, peer_id) == 0)
                        {
                            continue;
                        }
                        String pk = tox_group_peer_get_public_key(group_num, peer_id);
                        if ((pk == null) || (pk.length() < PUBKEY_LEN_MIN))
                        {
                            continue;
                        }
                        pk = pk.toUpperCase();
                        if (pk.equalsIgnoreCase(self_pubkey) || (!seen.add(pk)))
                        {
                            continue;
                        }
                        final peer_entry e = new peer_entry();
                        e.pubkey = pk;
                        e.name = clean_name(tox_group_peer_get_name(group_num, peer_id));
                        res.add(e);
                    }
                    catch (Exception ignored)
                    {
                    }
                }
            }
        }
        catch (Exception ignored)
        {
        }

        Collections.sort(res, (p1, p2) -> p1.name.compareToIgnoreCase(p2.name));
        return res;
    }

    private static String clean_name(String name)
    {
        if ((name == null) || (name.length() == 0) || (name.equals("-1")))
        {
            return "*unknown*";
        }
        return name;










    }

    private static void show_sheet(final GroupMessageListActivity a, final List<peer_entry> peers, final Callback cb)
    {
        final BottomSheetDialog dialog = new BottomSheetDialog(a);
        final LayoutInflater inflater = LayoutInflater.from(a);
        final View content = inflater.inflate(R.layout.group_private_peer_sheet, null);
        final LinearLayout list = content.findViewById(R.id.group_private_peer_list);
        final ScrollView peer_scroll = content.findViewById(R.id.group_private_peer_scroll);

        for (final peer_entry e : peers)
        {
            final View row = inflater.inflate(R.layout.group_private_peer_row, list, false);
            bind_row(a, row, e);
            row.setOnClickListener(v ->
            {
                dialog.dismiss();
                cb.on_peer_picked(e.pubkey, e.name);
            });
            // The rows are clickable, so they consume ACTION_DOWN themselves.
            // That means the ScrollView's own OnTouchListener may never see
            // the gesture, and the surrounding BottomSheetBehavior can start
            // dragging the whole sheet. Block interception only ABOVE the
            // ScrollView, so the ScrollView can still intercept the move and
            // scroll the list. Returning false keeps the row click intact.
            row.setOnTouchListener(new View.OnTouchListener()
            {
                @Override
                public boolean onTouch(View v, MotionEvent event)
                {
                    peer_scroll.getParent().requestDisallowInterceptTouchEvent(true);
                    return false;
                }
            });
            list.addView(row);
        }

        if (peers.isEmpty())
        {
            final TextView empty = new TextView(a);
            empty.setText(R.string.chat_private_no_peers);
            empty.setTextColor(ChatUI.metadataColor(a));
            empty.setTextSize(EMPTY_TEXT_SP);
            empty.setPadding(ChatUI.dp(a, EMPTY_PAD_H_DP), ChatUI.dp(a, EMPTY_PAD_TOP_DP), ChatUI.dp(a, EMPTY_PAD_H_DP), ChatUI.dp(a, EMPTY_PAD_BOTTOM_DP));
            list.addView(empty);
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

        // Only the header may move the sheet. When a gesture starts inside
        // the peer list we tell the surrounding CoordinatorLayout to keep
        // its hands off, so the list scrolls instead of the whole sheet
        // sliding down. Returning false lets the ScrollView handle the
        // gesture normally.
        // A ScrollView is a nested scrolling child: without this it would
        // hand its scroll to the bottom sheet, which again moves the sheet
        // instead of the list.
        ViewCompat.setNestedScrollingEnabled(peer_scroll, false);
        peer_scroll.setOnTouchListener(new View.OnTouchListener()
        {
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                return false;
            }
        });

        dialog.show();

        // keep the sheet a sheet: cap the peer list at ~55% of the screen.
        // Run after show() so the views are attached and measured.
        final ScrollView scroll = peer_scroll;
        final int max_height = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.55f);
        scroll.post(() ->
        {
            if (list.getHeight() > max_height)
            {
                final ViewGroup.LayoutParams lp = scroll.getLayoutParams();
                lp.height = max_height;
                scroll.setLayoutParams(lp);
            }
        });
    }

    private static void bind_row(GroupMessageListActivity a, View row, peer_entry e)
    {
        final int peer_color = ChatUI.senderColor(a, e.pubkey);

        // round avatar in the peer color with the first letter of the name
        final ImageView avatar = row.findViewById(R.id.gpp_avatar);
        avatar.setBackground(null);
        avatar.setPadding(0, 0, 0, 0);
        avatar.clearColorFilter();
        String letter = "?";
        if ((e.name != null) && (e.name.trim().length() > 0))
        {
            letter = e.name.trim().substring(0, 1).toUpperCase(java.util.Locale.ROOT);
        }
        avatar.setImageDrawable(TextDrawable.builder().beginConfig().
                textColor(ColorHelper.isColorDarkBrightness(peer_color) ? Color.WHITE : Color.parseColor("#DE000000")).
                bold().endConfig().buildRound(letter, peer_color));

        final TextView name = row.findViewById(R.id.gpp_name);
        name.setText(e.name);
        name.setTextColor(peer_color);

        final TextView shortid = row.findViewById(R.id.gpp_shortid);
        shortid.setText(ChatUI.shortPeerId(e.pubkey));

        final View dot = row.findViewById(R.id.gpp_status_dot);
        final GradientDrawable dot_bg = new GradientDrawable();
        dot_bg.setShape(GradientDrawable.OVAL);
        dot_bg.setColor(ChatUI.color(a, R.color.chat_delivery_direct));
        dot.setBackground(dot_bg);

        final TextView status = row.findViewById(R.id.gpp_status);
        status.setText(R.string.chat_online);
    }
}
