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
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.zoffcc.applications.sorm.GroupPeerDB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import androidx.core.content.ContextCompat;

import static com.zoffcc.applications.trifa.HelperGroup.tox_group_by_groupid__wrapper;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_get_peerlist;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_connection_status;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_name;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_public_key;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_self_get_public_key;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/**
 * Concept A: bottom sheet that picks the recipient for a private message
 * inside an NGC group chat. Online peers come from the live tox peer list;
 * offline peers are filled in from the local peer DB and shown disabled,
 * because a private message needs a connected peer. Every row carries the
 * peer color from the chat bubble master palette (ChatUI.senderColor),
 * the peer name, its short id and an online/offline status.
 */
final class GroupPrivatePeerPicker
{
    private static final String TAG = "trifa.GrpcPrivPeerPicker";

    interface Callback
    {
        void on_peer_picked(String peer_pubkey, String peer_name);
    }

    private static class peer_entry
    {
        String pubkey;
        String name;
        boolean online;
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
     * Snapshot of the group roster for the picker: currently connected peers
     * from the tox peer list first, then offline peers known from the local
     * peer DB. Self is never offered as a private recipient.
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
                        String pk = tox_group_peer_get_public_key(group_num, peer_id);
                        if ((pk == null) || (pk.length() < 10))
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
                        e.online = tox_group_peer_get_connection_status(group_num, peer_id) != 0;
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

        // offline peers: everyone the group ever saw, minus the live roster
        try
        {
            @SuppressWarnings("unchecked")
            final List<GroupPeerDB> db_peers = orma.selectFromGroupPeerDB().group_identifierEq(groupid_local).toList();
            for (GroupPeerDB p : db_peers)
            {
                try
                {
                    String pk = p.tox_group_peer_pubkey;
                    if ((pk == null) || (pk.length() < 10))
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
                    e.online = false;
                    e.name = clean_name(p.peer_name);
                    res.add(e);
                }
                catch (Exception ignored)
                {
                }
            }
        }
        catch (Exception ignored)
        {
        }

        // online peers first, then alphabetical by name
        Collections.sort(res, (p1, p2) -> {
            if (p1.online != p2.online)
            {
                return p1.online ? -1 : 1;
            }
            return p1.name.compareToIgnoreCase(p2.name);
        });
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

        for (final peer_entry e : peers)
        {
            final View row = inflater.inflate(R.layout.group_private_peer_row, list, false);
            bind_row(a, row, e);
            if (e.online)
            {
                row.setOnClickListener(v -> {
                    dialog.dismiss();
                    cb.on_peer_picked(e.pubkey, e.name);
                });
            }
            else
            {
                // offline peers can't receive private messages: grey out
                // and make the row unselectable, the hint line explains why
                row.setAlpha(0.45f);
                row.setEnabled(false);
                row.setClickable(false);
            }
            list.addView(row);
        }

        if (peers.isEmpty())
        {
            final TextView empty = new TextView(a);
            empty.setText(R.string.chat_private_no_peers);
            empty.setTextColor(ChatUI.metadataColor(a));
            empty.setTextSize(14f);
            empty.setPadding(ChatUI.dp(a, 18), ChatUI.dp(a, 12), ChatUI.dp(a, 18), ChatUI.dp(a, 16));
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

        // keep the sheet a sheet: cap the peer list at ~55% of the screen
        final ScrollView scroll = content.findViewById(R.id.group_private_peer_scroll);
        final int max_height = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.55f);
        scroll.post(() -> {
            if (list.getHeight() > max_height)
            {
                final ViewGroup.LayoutParams lp = scroll.getLayoutParams();
                lp.height = max_height;
                scroll.setLayoutParams(lp);
            }
        });

        dialog.show();
    }

    private static void bind_row(GroupMessageListActivity a, View row, peer_entry e)
    {
        final int peer_color = ChatUI.senderColor(a, e.pubkey);

        final ImageView avatar = row.findViewById(R.id.gpp_avatar);
        final GradientDrawable avatar_bg = new GradientDrawable();
        avatar_bg.setShape(GradientDrawable.OVAL);
        avatar_bg.setColor(peer_color);
        avatar.setBackground(avatar_bg);
        avatar.setImageResource(R.drawable.chat_ic_smile);
        avatar.setColorFilter(HelperGeneric.isColorDarkBrightness(peer_color) ?
                              Color.WHITE : Color.parseColor("#DE000000"));

        final TextView name = row.findViewById(R.id.gpp_name);
        name.setText(e.name);
        name.setTextColor(peer_color);

        final TextView shortid = row.findViewById(R.id.gpp_shortid);
        shortid.setText(ChatUI.shortPeerId(e.pubkey));

        final View dot = row.findViewById(R.id.gpp_status_dot);
        final GradientDrawable dot_bg = new GradientDrawable();
        dot_bg.setShape(GradientDrawable.OVAL);
        dot_bg.setColor(e.online ? ChatUI.color(a, R.color.chat_accent) : ChatUI.metadataColor(a));
        dot.setBackground(dot_bg);

        final TextView status = row.findViewById(R.id.gpp_status);
        status.setText(e.online ? R.string.chat_online : R.string.chat_offline);
    }
}
