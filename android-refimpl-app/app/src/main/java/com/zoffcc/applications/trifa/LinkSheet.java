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
import android.net.Uri;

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
     * alphabets, the real name and a warning. Null if there is no host.
     */
    private static String website_info(Context c, String url)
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
        String info = c.getString(R.string.link_dialog_site) + " " + real_host;
        final boolean other_alphabets = (!real_host.equalsIgnoreCase(host)) ||
                                        real_host.toLowerCase(Locale.ROOT).contains(PUNYCODE_MARK);
        if (other_alphabets)
        {
            info = info + PARAGRAPH + c.getString(R.string.link_dialog_idn_warning);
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
