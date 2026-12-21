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
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;

import java.net.IDN;
import java.util.Locale;

import static com.zoffcc.applications.trifa.HelperFriend.add_friend_real;

/**
 * The bottom sheet that opens on a tap on a link, an email address or a
 * ToxID in a chat message. It shows the whole text first, then the actions.
 * Nothing is opened, sent or added without a tap on an action row.
 * <p>
 * For a website the sheet also shows the real website (host) on its own
 * line. A host written with letters from other alphabets is shown in its
 * real form ("xn--...", punycode) together with a warning, because such a
 * name can look exactly like another website.
 */
final class LinkSheet
{
    private static final String TAG = "trifa.LinkSheet";
    private static final String HTTP_PREFIX = "http://";
    private static final String PROTOCOL_MARK = "://";
    private static final String PUNYCODE_MARK = "xn--";
    private static final String PARAGRAPH = "\n\n";
    private static final String MAILTO = "mailto";
    private static final String TOX_PREFIX = "tox:";
    private static final String TEXT_PLAIN = "text/plain";

    // website sheet: sizes in sp, the link scrolls after LINK_MAX_LINES lines
    private static final float LINK_TEXT_SP = 17f;
    private static final int LINK_MAX_LINES = 8;
    private static final float WEBSITE_TEXT_SP = 16f;
    private static final float WARNING_TEXT_SP = 15f;
    private static final float WEBSITE_SPACE_ABOVE_DP = 8f;

    private LinkSheet()
    {
    }

    // ------------------------------------------------------------------
    // website
    // ------------------------------------------------------------------

    /** A link to a website: Open link, Copy, Share. */
    static void show_url(final Context c, final String link_text)
    {
        try
        {
            String url = link_text;
            // no protocol given: open it as http, like before
            if (!url.contains(PROTOCOL_MARK))
            {
                url = HTTP_PREFIX + url;
            }
            final String url_to_open = url;

            final TrifaSheet sheet = TrifaSheet.create(c, url_to_open, website_info(c, url_to_open));
            sheet.full_title();
            sheet.scrolling_title(LINK_TEXT_SP, LINK_MAX_LINES);
            sheet.meta_style(WEBSITE_TEXT_SP, WEBSITE_SPACE_ABOVE_DP);
            sheet.action(R.drawable.sheet_ic_open, R.string.link_sheet_open, new Runnable()
            {
                @Override
                public void run()
                {
                    open_in_other_app(c, url_to_open);
                }
            });
            sheet.action(R.drawable.chat_ic_copy, R.string.chat_sheet_copy, new Runnable()
            {
                @Override
                public void run()
                {
                    ChatMessageSheet.copy_text(c, url_to_open);
                }
            });
            sheet.action(R.drawable.chat_ic_share, R.string.chat_sheet_share, new Runnable()
            {
                @Override
                public void run()
                {
                    share_text(c, url_to_open);
                }
            });
            sheet.show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * "Website: example.org" and, for a name with letters from other
     * alphabets, the real name and a warning. The website name is bold and
     * in the normal text color, so it is the easiest part to read.
     * Null if there is no host.
     */
    private static CharSequence website_info(Context c, String url)
    {
        String host = null;
        try
        {
            host = Uri.parse(url).getHost();
        }
        catch (Exception ignored)
        {
            // not a link with a host
        }
        if ((host == null) || (host.length() == 0))
        {
            return null;
        }
        String real_host = host;
        try
        {
            real_host = IDN.toASCII(host, IDN.ALLOW_UNASSIGNED);
        }
        catch (Exception ignored)
        {
            // not a valid name: show it as it is
        }

        final SpannableStringBuilder info = new SpannableStringBuilder();
        info.append(c.getString(R.string.link_dialog_site));
        info.append(" ");
        final int host_start = info.length();
        info.append(real_host);
        info.setSpan(new StyleSpan(Typeface.BOLD), host_start, info.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        info.setSpan(new ForegroundColorSpan(ChatUI.color(c, R.color.chat_text)), host_start, info.length(),
                     Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

        final boolean other_alphabets = (!real_host.equalsIgnoreCase(host)) ||
                                        real_host.toLowerCase(Locale.ROOT).contains(PUNYCODE_MARK);
        if (other_alphabets)
        {
            final int warning_start = info.length();
            info.append(PARAGRAPH);
            info.append(c.getString(R.string.link_dialog_idn_warning));
            final int warning_px = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, WARNING_TEXT_SP,
                                                                        c.getResources().getDisplayMetrics()));
            info.setSpan(new AbsoluteSizeSpan(warning_px), warning_start, info.length(),
                         Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return info;
    }

    private static void open_in_other_app(Context c, String url)
    {
        try
        {
            c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // email
    // ------------------------------------------------------------------

    /** An email address: Send email, Copy. */
    static void show_email(final Context c, final String email_addr)
    {
        try
        {
            final TrifaSheet sheet = TrifaSheet.create(c, email_addr, null);
            sheet.full_title();
            sheet.action(R.drawable.sheet_ic_mail, R.string.link_sheet_send_email, new Runnable()
            {
                @Override
                public void run()
                {
                    send_email(c, email_addr);
                }
            });
            sheet.action(R.drawable.chat_ic_copy, R.string.chat_sheet_copy, new Runnable()
            {
                @Override
                public void run()
                {
                    ChatMessageSheet.copy_text(c, email_addr);
                }
            });
            sheet.show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private static void send_email(Context c, String email_addr)
    {
        try
        {
            final Intent email_intent = new Intent(Intent.ACTION_SENDTO, Uri.fromParts(MAILTO, email_addr, null));
            email_intent.setType("message/rfc822");
            c.startActivity(Intent.createChooser(email_intent, null));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // ToxID
    // ------------------------------------------------------------------

    /** A ToxID: Add Friend, Copy. */
    static void show_toxid(final Context c, final String toxid)
    {
        try
        {
            final String shown = toxid.toUpperCase(Locale.ROOT);
            final TrifaSheet sheet = TrifaSheet.create(c, shown, null);
            sheet.full_title();
            sheet.action(R.drawable.chat_ic_new_peer, R.string.add_friend_activity_add, new Runnable()
            {
                @Override
                public void run()
                {
                    add_as_friend(toxid);
                }
            });
            sheet.action(R.drawable.chat_ic_copy, R.string.chat_sheet_copy, new Runnable()
            {
                @Override
                public void run()
                {
                    ChatMessageSheet.copy_text(c, shown);
                }
            });
            sheet.show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Sends the friend request, exactly like the old dialog did. */
    private static void add_as_friend(String toxid)
    {
        try
        {
            final String friend_tox_id = toxid.toUpperCase(Locale.ROOT).replace(" ", "").
                    replaceFirst(TOX_PREFIX.toUpperCase(Locale.ROOT), "");
            add_friend_real(friend_tox_id);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    /** Opens the Android share sheet with this text. */
    private static void share_text(Context c, String text)
    {
        try
        {
            final Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(TEXT_PLAIN);
            send.putExtra(Intent.EXTRA_TEXT, text);
            c.startActivity(Intent.createChooser(send, null));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
