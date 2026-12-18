package com.zoffcc.applications.trifa;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;

import com.luseen.autolinklibrary.EmojiTextViewLinks;

import static com.zoffcc.applications.trifa.MainActivity.PREF__global_font_size;
import static com.zoffcc.applications.trifa.TRIFAGlobals.CONFERENCE_CHAT_BG_CORNER_RADIUS_IN_PX;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MESSAGE_EMOJI_SIZE;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MESSAGE_TEXT_SIZE;

/**
 * Draws the "load older messages" / "load all messages" row at the top of a
 * chat. Shared by the friend, group and conference message lists.
 */
final class ChatPagingRow
{
    /** How much the white text is darkened on a dark row (0 = not at all). */
    private static final float DARK_ROW_DARKEN_FACTOR = 0.1f;
    /** A rounded rectangle needs one radius value for each of its 8 corner sides. */
    private static final int CORNER_VALUES = 8;

    private ChatPagingRow()
    {
        // only static helpers
    }

    /**
     * Fills the row: text, text size, a rounded background in the color that
     * belongs to the key, and the tap listener.
     *
     * @param color_key the public key the row color is made from
     */
    static void bind(final Context context, final EmojiTextViewLinks textView, final ViewGroup textView_container,
                     final ViewGroup layout_message_container, final View.OnClickListener onclick_listener,
                     final String text, final String color_key)
    {
        try
        {
            textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, MESSAGE_TEXT_SIZE[PREF__global_font_size]);
            layout_message_container.setBackgroundColor(Color.TRANSPARENT);
            layout_message_container.setOnClickListener(onclick_listener);
            textView.setOnClickListener(onclick_listener);
            textView.setEmojiSize((int) HelperGeneric.dp2px(MESSAGE_EMOJI_SIZE[PREF__global_font_size]));
            int row_color = context.getResources().getColor(R.color.material_drawer_background);
            textView.setTextColor(Color.BLACK);

            try
            {
                row_color = ChatColors.get_shade(
                        ChatColors.PeerAvatarColors[ColorHelper.hash_to_bucket(color_key, ChatColors.get_size())],
                        color_key);
                if (ColorHelper.isColorDarkBrightness(row_color))
                {
                    textView.setTextColor(ColorHelper.darkenColor(Color.WHITE, DARK_ROW_DARKEN_FACTOR));
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            textView.setAutoLinkText(text);

            // the rounded background is made by hand here, so its color can change
            final float[] radii = new float[CORNER_VALUES];
            java.util.Arrays.fill(radii, CONFERENCE_CHAT_BG_CORNER_RADIUS_IN_PX);
            final GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.RECTANGLE);
            shape.setCornerRadii(radii);
            shape.setColor(row_color);
            textView_container.setBackground(shape);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Text of the "load all messages" row, for example "Load all messages (120 older)".
     * Shared by the friend, group and conference message lists.
     */
    static String load_all_text(final long older_messages_count)
    {
        return UiFormat.text(R.string.chat_load_all_messages) + " (" + older_messages_count + " " +
               UiFormat.text(R.string.chat_older) + ")";
    }
}
