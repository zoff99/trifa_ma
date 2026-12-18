package com.zoffcc.applications.trifa;

import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;

import com.luseen.autolinklibrary.EmojiTextViewLinks;

import static com.zoffcc.applications.trifa.MainActivity.PREF__global_font_size;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MESSAGE_TEXT_SIZE;

/**
 * Fills the "load all messages" card at the top of a chat. Shared by the friend, group and conference message lists.
 */
final class ChatPagingRow
{
    /** Splits the row text into the title and the second line. */
    private static final String LINE_SEPARATOR = "\n";
    /** The second line is this many sp smaller than the title. */
    private static final int SUBTITLE_SMALLER_BY_SP = 2;

    private ChatPagingRow()
    {
        // only static helpers
    }

    /**
     * Fills the row card: title, the smaller second line and the tap listener.
     * The tap listener goes on the card, so the card shows the touch ripple.
     *
     * @param text title and second line, joined by LINE_SEPARATOR (see load_all_text)
     */
    static void bind_card(final EmojiTextViewLinks title_view, final ViewGroup card,
                          final View.OnClickListener onclick_listener, final String text)
    {
        try
        {
            String title = "";
            String subtitle = "";
            if (text != null)
            {
                final int split_at = text.indexOf(LINE_SEPARATOR);
                if (split_at >= 0)
                {
                    title = text.substring(0, split_at);
                    subtitle = text.substring(split_at + LINE_SEPARATOR.length());
                }
                else
                {
                    title = text;
                }
            }

            final int title_size_sp = MESSAGE_TEXT_SIZE[PREF__global_font_size];
            title_view.setTextSize(TypedValue.COMPLEX_UNIT_SP, title_size_sp);
            // plain text on purpose: with link handling the text would swallow the tap
            title_view.setText(title);

            final android.widget.TextView subtitle_view = card.findViewById(R.id.chat_paging_subtitle);
            if (subtitle_view != null)
            {
                subtitle_view.setTextSize(TypedValue.COMPLEX_UNIT_SP, title_size_sp - SUBTITLE_SMALLER_BY_SP);
                subtitle_view.setText(subtitle);
                subtitle_view.setVisibility(subtitle.isEmpty() ? View.GONE : View.VISIBLE);
            }

            card.setOnClickListener(onclick_listener);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Text of the "load all messages" row: the title and, after LINE_SEPARATOR,
     * the second line, for example "Load all messages" and "120 older".
     * Shared by the friend, group and conference message lists.
     */
    static String load_all_text(final long older_messages_count)
    {
        return UiFormat.text(R.string.chat_load_all_messages) + LINE_SEPARATOR + older_messages_count + " " +
               UiFormat.text(R.string.chat_older);
    }
}
