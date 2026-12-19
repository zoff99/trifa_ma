package com.zoffcc.applications.trifa;

import android.content.Context;
import android.graphics.Color;
import android.view.View;

import com.luseen.autolinklibrary.AutoLinkMode;
import com.luseen.autolinklibrary.AutoLinkOnClickListener;
import com.luseen.autolinklibrary.EmojiTextViewLinks;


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
                LinkSheet.show_url(context, text);
            }
            else if (autoLinkMode == AutoLinkMode.MODE_EMAIL)
            {
                LinkSheet.show_email(context, text);
            }
            else if (autoLinkMode == AutoLinkMode.MODE_MENTION)
            {
                LinkSheet.show_url(context, TWITTER_URL + text.replaceFirst(MENTION_PREFIX_REGEX, ""));
            }
            else if (autoLinkMode == AutoLinkMode.MODE_HASHTAG)
            {
                LinkSheet.show_url(context, TWITTER_HASHTAG_URL + text.replaceFirst(HASHTAG_PREFIX_REGEX, ""));
            }
            else if (autoLinkMode == AutoLinkMode.MODE_CUSTOM)
            {
                // tox: urls
                LinkSheet.show_toxid(context, text);
            }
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
