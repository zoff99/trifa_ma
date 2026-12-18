package com.zoffcc.applications.trifa;

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.View;

import com.luseen.autolinklibrary.AutoLinkMode;
import com.luseen.autolinklibrary.AutoLinkOnClickListener;
import com.luseen.autolinklibrary.EmojiTextViewLinks;

import androidx.appcompat.app.AlertDialog;

import static com.zoffcc.applications.trifa.HelperFriend.add_friend_real;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOXURL_PATTERN;

/**
 * Shared code of the text message bubbles (friend, group and conference chat):
 * taps, long presses and the links inside the text.
 * <p>
 * Every link opens a dialog first, so a mis-tap never opens anything by itself.
 */
final class ChatTextLinks
{
    /** Mentions and hashtags start with "@" or "#"; the link uses the text after it. */
    private static final String MENTION_PREFIX_REGEX = "^@";
    private static final String HASHTAG_PREFIX_REGEX = "^#";
    /** A matched link can start with one space (see TOXURL_PATTERN). */
    private static final String LEADING_SPACE_REGEX = "^\\s";
    private static final String TWITTER_URL = "https://twitter.com/";
    private static final String TWITTER_HASHTAG_URL = "https://twitter.com/hashtag/";

    /** How much white text and yellow links are darkened on a dark bubble (0 = not at all). */
    private static final float DARK_BUBBLE_DARKEN_FACTOR = 0.1f;

    private ChatTextLinks()
    {
        // only static helpers
    }

    /**
     * Sets up the message text of a bubble:
     * a tap selects or opens the message (like a tap on the bubble),
     * a long press starts selecting, and links open their dialog.
     */
    static void bind_text_view(final Context context, final EmojiTextViewLinks textView, final View bubble)
    {
        try
        {
            textView.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View view)
                {
                    // a tap on a link already opened its dialog: no message sheet then
                    if (textView.link_was_just_clicked())
                    {
                        return;
                    }
                    bubble.performClick();
                }
            });

            textView.setOnLongClickListener(new View.OnLongClickListener()
            {
                @Override
                public boolean onLongClick(View view)
                {
                    bubble.performLongClick();
                    return true;
                }
            });

            textView.setAutoLinkOnClickListener(new AutoLinkOnClickListener()
            {
                @Override
                public void onAutoLinkTextClick(AutoLinkMode autoLinkMode, String matchedText)
                {
                    on_link_clicked(context, autoLinkMode, matchedText);
                }
            });

            textView.setCustomRegex(TOXURL_PATTERN);
            textView.addAutoLinkMode(AutoLinkMode.MODE_URL, AutoLinkMode.MODE_EMAIL, AutoLinkMode.MODE_HASHTAG,
                                     AutoLinkMode.MODE_MENTION, AutoLinkMode.MODE_CUSTOM);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** A link in a message was tapped: ask first, then open it. */
    static void on_link_clicked(final Context context, final AutoLinkMode autoLinkMode, final String matchedText)
    {
        try
        {
            if ((context == null) || (matchedText == null))
            {
                return;
            }
            final String text = matchedText.replaceFirst(LEADING_SPACE_REGEX, "");
            if (autoLinkMode == AutoLinkMode.MODE_URL)
            {
                HelperGeneric.show_open_url_dialog(context, text);
            }
            else if (autoLinkMode == AutoLinkMode.MODE_EMAIL)
            {
                show_email_dialog(context, context.getString(R.string.link_dialog_title_email), text);
            }
            else if (autoLinkMode == AutoLinkMode.MODE_MENTION)
            {
                HelperGeneric.show_open_url_dialog(context, TWITTER_URL + text.replaceFirst(MENTION_PREFIX_REGEX, ""));
            }
            else if (autoLinkMode == AutoLinkMode.MODE_HASHTAG)
            {
                HelperGeneric.show_open_url_dialog(context, TWITTER_HASHTAG_URL + text.replaceFirst(HASHTAG_PREFIX_REGEX, ""));
            }
            else if (autoLinkMode == AutoLinkMode.MODE_CUSTOM)
            {
                // tox: urls
                show_toxid_dialog(context, context.getString(R.string.link_dialog_title_toxid), text);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Asks "Send email?" and then opens the email app for this address. */
    static void show_email_dialog(final Context c, final String title, final String email_addr)
    {
        try
        {
            final AlertDialog.Builder builder = new AlertDialog.Builder(c);
            builder.setMessage(email_addr).setTitle(title).setCancelable(false);
            builder.setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    try
                    {
                        Intent emailIntent = new Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", email_addr, null));
                        emailIntent.setType("message/rfc822");
                        c.startActivity(Intent.createChooser(emailIntent, null));
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                    dialog.dismiss();
                }
            });
            builder.setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                }
            });
            final AlertDialog alert = builder.create();
            alert.show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Asks "Add ToxID as friend?" and then sends the friend request. */
    static void show_toxid_dialog(final Context c, final String title, final String toxid)
    {
        try
        {
            final AlertDialog.Builder builder = new AlertDialog.Builder(c);
            builder.setMessage(toxid.toUpperCase()).setTitle(title).setCancelable(false);
            builder.setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    try
                    {
                        String friend_tox_id = toxid.toUpperCase().replace(" ", "").
                                replaceFirst("tox:", "").replaceFirst("TOX:", "").replaceFirst("Tox:", "");
                        add_friend_real(friend_tox_id);
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                    dialog.dismiss();
                }
            });
            builder.setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                }
            });
            final AlertDialog alert = builder.create();
            alert.show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Picks readable colors for the text of a bubble with the color of the peer:
     * black text on a light bubble; on a dark bubble nearly white text and
     * yellow links.
     */
    static void apply_text_colors_for_bubble(final EmojiTextViewLinks textView, final int bubble_color)
    {
        try
        {
            textView.setTextColor(Color.BLACK);

            if (ColorHelper.isColorDarkBrightness(bubble_color))
            {
                textView.setTextColor(ColorHelper.darkenColor(Color.WHITE, DARK_BUBBLE_DARKEN_FACTOR));
                final int link_color = ColorHelper.darkenColor(Color.YELLOW, DARK_BUBBLE_DARKEN_FACTOR);
                textView.setMentionModeColor(link_color);
                textView.setHashtagModeColor(link_color);
                textView.setUrlModeColor(link_color);
                textView.setPhoneModeColor(link_color);
                textView.setEmailModeColor(link_color);
                textView.setCustomModeColor(link_color);
                textView.setLinkTextColor(link_color);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
