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

import android.app.Activity;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.CharacterStyle;
import android.text.style.StyleSpan;
import android.text.style.UpdateAppearance;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import static com.zoffcc.applications.trifa.ToxVars.TOX_GROUP_MAX_MESSAGE_LENGTH;
import static com.zoffcc.applications.trifa.ToxVars.TOX_MSGV3_MAX_MESSAGE_LENGTH;

/**
 * Tells the user when the text in the message input is too long for one message.
 * <p>
 * Up to LongTextSplit.PARTS_MAX messages: a line above the input says how many messages it will be,
 * and the send button shows the number.
 * More than that: the line says that it is too long, the part that is too much is marked red,
 * and the send button is off.
 * While a message is edited the text must fit into one message, because an edit is never split.
 * <p>
 * The text itself is never changed here.
 */
final class ComposerLongText
{
    private static final String TAG = "trifa.ComposerLongText";

    private static final float BUTTON_OFF_ALPHA = 0.35f;
    private static final float BUTTON_ON_ALPHA = 1f;

    private ComposerLongText()
    {
    }

    /** Call this after every change of the text. */
    static void refresh(final Activity a, final boolean is_group, final EditText input, final ImageButton send_button)
    {
        try
        {
            final String text = input.getText().toString();
            if ((!is_group) && (((MessageListActivity) a).composer_edit.is_on()))
            {
                refresh_for_edit((MessageListActivity) a, text, input, send_button);
                return;
            }

            final LongTextSplit long_text = is_group ? new LongTextSplit(text, TOX_GROUP_MAX_MESSAGE_LENGTH) :
                    split_for_friend((MessageListActivity) a, text);

            remove_red_mark(input.getText());
            if (long_text.is_too_long())
            {
                show_too_long(a, input, long_text.get_too_much_start(),
                              a.getString(R.string.chat_long_text_max, LongTextSplit.PARTS_MAX));
                show_button(send_button, false, 0);
            }
            else if (long_text.count() > 1)
            {
                show_count(a, long_text.count());
                show_button(send_button, true, long_text.count());
            }
            else
            {
                a.findViewById(R.id.chat_long_text_bar).setVisibility(View.GONE);
                show_button(send_button, true, 0);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "refresh:EE:" + e.getMessage());
        }
    }

    private static void refresh_for_edit(final MessageListActivity a, final String text, final EditText input,
                                         final ImageButton send_button)
    {
        final int one_message = new LongTextSplit(text, a.composer_edit.get_max_bytes()).chars_for_one_message();
        remove_red_mark(input.getText());
        if (one_message < text.length())
        {
            show_too_long(a, input, one_message, a.getString(R.string.chat_edit_max));
            show_button(send_button, false, 0);
        }
        else
        {
            a.findViewById(R.id.chat_long_text_bar).setVisibility(View.GONE);
            show_button(send_button, !text.trim().isEmpty(), 0);
        }
    }

    /** How long one message can be depends on the friend. */
    private static LongTextSplit split_for_friend(final MessageListActivity a, final String text)
    {
        final LongTextSplit short_parts = new LongTextSplit(text, TOX_MSGV3_MAX_MESSAGE_LENGTH);
        if (short_parts.count() <= 1)
        {
            // fits for every friend. so the database is not needed after every letter
            return short_parts;
        }
        final String friend_pubkey = HelperFriend.tox_friend_get_public_key__wrapper(a.get_current_friendnum());
        return new LongTextSplit(text, HelperGeneric.max_text_bytes_for_friend(friend_pubkey));
    }

    private static void show_count(final Activity a, final int count)
    {
        final String messages = a.getResources().getQuantityString(R.plurals.chat_long_text_count, count, count);
        final String line = a.getString(R.string.chat_long_text_split, messages);
        show_bar(a, line, messages, R.drawable.chat_ic_info, R.color.chat_text, R.color.chat_long_text_bg);
    }

    private static void show_too_long(final Activity a, final EditText input, final int too_much_start,
                                      final String what_to_do)
    {
        final String too_long = a.getString(R.string.chat_long_text_too_long);
        final String line = too_long + " " + what_to_do;
        show_bar(a, line, too_long, R.drawable.chat_ic_error_outline, R.color.chat_ft_cancel, R.color.chat_composer);

        final Editable e = input.getText();
        e.setSpan(new RedMark(ChatUI.color(a, R.color.chat_long_text_mark)), too_much_start, e.length(),
                  Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static void show_bar(final Activity a, final String line, final String bold_part, final int icon_res,
                                 final int color_res, final int background_res)
    {
        final SpannableStringBuilder text = new SpannableStringBuilder(line);
        final int bold_start = line.indexOf(bold_part);
        if (bold_start >= 0)
        {
            text.setSpan(new StyleSpan(Typeface.BOLD), bold_start, bold_start + bold_part.length(),
                         Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        final View bar = a.findViewById(R.id.chat_long_text_bar);
        final ImageView icon = a.findViewById(R.id.chat_long_text_icon);
        final TextView text_view = a.findViewById(R.id.chat_long_text_text);
        bar.setBackgroundColor(ChatUI.color(a, background_res));
        icon.setImageResource(icon_res);
        icon.setColorFilter(ChatUI.color(a, color_res));
        text_view.setTextColor(ChatUI.color(a, color_res));
        if (!line.contentEquals(text_view.getText()))
        {
            // only when it is different, or a screen reader would read it after every letter
            text_view.setText(text);
        }
        bar.setVisibility(View.VISIBLE);
    }

    private static void show_button(final ImageButton send_button, final boolean on, final int count)
    {
        send_button.setEnabled(on);
        send_button.setAlpha(on ? BUTTON_ON_ALPHA : BUTTON_OFF_ALPHA);
        send_button.getOverlay().clear();
        if (count > 1)
        {
            send_button.getOverlay().add(new SendCountBadge(send_button.getContext(), count));
        }
    }

    private static void remove_red_mark(final Spannable text)
    {
        for (RedMark mark : text.getSpans(0, text.length(), RedMark.class))
        {
            text.removeSpan(mark);
        }
    }

    /** Not a BackgroundColorSpan, because that would be copied together with the text. */
    private static final class RedMark extends CharacterStyle implements UpdateAppearance
    {
        private final int color;

        RedMark(final int color_)
        {
            color = color_;
        }

        @Override
        public void updateDrawState(final TextPaint paint)
        {
            paint.bgColor = color;
        }
    }
}
