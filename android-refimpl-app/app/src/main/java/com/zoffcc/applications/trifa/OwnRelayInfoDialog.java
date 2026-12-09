/*
 * TRIfA, Java part of Tox Reference Implementation for Android
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * Popup with information about our own toxproxy. It is opened by tapping the
 * TRIfA app icon in the top bar of the main list. The look follows the info
 * pages (same colors, cards and fonts), so it works in light and dark mode.
 */
package com.zoffcc.applications.trifa;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import static com.zoffcc.applications.trifa.HelperRelay.get_own_relay_connection_status_real;
import static com.zoffcc.applications.trifa.HelperRelay.get_own_relay_pubkey;
import static com.zoffcc.applications.trifa.HelperRelay.have_own_relay;

final class OwnRelayInfoDialog
{
    private OwnRelayInfoDialog()
    {
    }

    // FLOW toxproxy | out | ui | own toxproxy info dialog (ToxID + connection status)
    /**
     * Show the popup. If we have our own toxproxy it shows its state and its
     * pubkey, otherwise it explains that no toxproxy is set up.
     */
    static void show(final Context context)
    {
        final LayoutInflater inflater = LayoutInflater.from(context);
        final View content = inflater.inflate(R.layout.dialog_own_relay_info, null);

        final TextView title = content.findViewById(R.id.relay_dialog_title);
        final View status_row = content.findViewById(R.id.relay_dialog_status_row);
        final View status_dot = content.findViewById(R.id.relay_dialog_status_dot);
        final TextView status_text = content.findViewById(R.id.relay_dialog_status);
        final View pubkey_card = content.findViewById(R.id.relay_dialog_pubkey_card);
        final TextView pubkey_text = content.findViewById(R.id.relay_dialog_pubkey);
        final ImageView copy_button = content.findViewById(R.id.relay_dialog_copy);
        final TextView hint = content.findViewById(R.id.relay_dialog_hint);
        final Button close_button = content.findViewById(R.id.relay_dialog_close);

        final AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setView(content);
        final AlertDialog dialog = builder.create();

        if (have_own_relay())
        {
            final String pubkey = get_own_relay_pubkey();
            title.setText(R.string.info_proxy_title);
            hint.setText(R.string.info_proxy_hint);

            pubkey_card.setVisibility(View.VISIBLE);
            pubkey_text.setText(pubkey);
            copy_button.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    copy_to_clipboard(context, pubkey);
                }
            });

            status_row.setVisibility(View.VISIBLE);
            show_connection_status(context, status_dot, status_text);
        }
        else
        {
            title.setText(R.string.info_proxy_none_title);
            hint.setText(R.string.info_proxy_none_hint);
            status_row.setVisibility(View.GONE);
            pubkey_card.setVisibility(View.GONE);
        }

        close_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                dialog.dismiss();
            }
        });

        dialog.show();

        // let the rounded corners of info_dialog_bg show through
        if (dialog.getWindow() != null)
        {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
    }

    /**
     * Turn the tox connection value of our own relay into a colored dot and
     * a short word. The values are the same ones the app icon uses:
     * 2 = UDP, 1 = TCP only, 0 = offline.
     */
    private static void show_connection_status(Context context, View dot, TextView text)
    {
        int status = get_own_relay_connection_status_real();
        int label;
        int color;

        if (status == 2)
        {
            label = R.string.info_proxy_udp;
            color = context.getResources().getColor(R.color.info_online);
        }
        else if (status == 1)
        {
            label = R.string.info_proxy_tcp;
            color = context.getResources().getColor(R.color.info_role_founder);
        }
        else
        {
            label = R.string.info_proxy_offline;
            color = context.getResources().getColor(R.color.info_danger);
        }

        text.setText(label);
        text.setTextColor(color);

        if (dot.getBackground() != null)
        {
            dot.getBackground().mutate().setColorFilter(color, PorterDuff.Mode.SRC_IN);
        }
    }

    private static void copy_to_clipboard(Context context, String text)
    {
        if (text == null)
        {
            return;
        }

        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("tox", text));
        Toast.makeText(context, R.string.info_copied, Toast.LENGTH_SHORT).show();
    }
}
