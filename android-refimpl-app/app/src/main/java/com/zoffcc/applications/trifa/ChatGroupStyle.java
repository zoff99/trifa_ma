package com.zoffcc.applications.trifa;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.ImageSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.widget.TextView;

/**
 * Look of the group chat (design C, sheet 10):
 * - incoming bubbles have a stripe in the sender's color on the left
 * - the sender line is "Name <middle dot> abc123" (name in the peer color, short key in grey)
 * - incoming messages show a small dot before the time: teal = received
 *   directly, amber = synced through other peers (with the count)
 * - private messages use one sand color for all peers
 */
public class ChatGroupStyle
{
    /** Width of the peer color stripe on incoming bubbles, in dp. */
    private static final int STRIPE_DP = 3;

    /** Small corner of a bubble (the "tail" corner), in dp. */
    private static final int TAIL_RADIUS_DP = 4;

    /** Size of the delivery dot, in dp. */
    private static final int DOT_DP = 7;

    /**
     * How strong the peer color stripe is: the peer color is mixed with the
     * bubble color. 1.0 = full peer color, 0.0 = only the bubble color.
     */
    private static final float STRIPE_STRENGTH_LIGHT = 0.55f;
    private static final float STRIPE_STRENGTH_DARK = 0.50f;

    /** The short public key is drawn a bit smaller than the name. */
    private static final float SHORT_ID_SIZE = 0.85f;

    private ChatGroupStyle()
    {
    }

    /**
     * Bubble background: the fill color with the bubble corners. With a
     * stripe color (not 0) the bubble gets a colored stripe on the left.
     */
    static Drawable bubble(Context c, boolean outgoing, int fill_color, int stripe_color)
    {
        final float big = c.getResources().getDimension(R.dimen.chat_bubble_radius);
        final float tail = ChatUI.dp(c, TAIL_RADIUS_DP);
        // order: top-left, top-right, bottom-right, bottom-left (x and y each)
        final float[] radii = outgoing ?
                              new float[]{big, big, tail, tail, big, big, big, big} :
                              new float[]{tail, tail, big, big, big, big, big, big};
        final GradientDrawable fill = new GradientDrawable();
        fill.setCornerRadii(radii);
        fill.setColor(fill_color);
        if (stripe_color == 0)
        {
            return fill;
        }
        final GradientDrawable stripe = new GradientDrawable();
        stripe.setCornerRadii(radii);
        stripe.setColor(stripe_color);
        final LayerDrawable layers = new LayerDrawable(new Drawable[]{stripe, fill});
        layers.setLayerInset(1, ChatUI.dp(c, STRIPE_DP), 0, 0, 0);
        return layers;
    }

    /** Stripe color: the peer color mixed with the bubble color, so it is not too bright. */
    static int stripe_color(Context c, int peer_color, int bubble_color)
    {
        final float strength = ChatUI.night(c) ? STRIPE_STRENGTH_DARK : STRIPE_STRENGTH_LIGHT;
        return androidx.core.graphics.ColorUtils.blendARGB(bubble_color, peer_color, strength);
    }

    /** Normal (not private) incoming bubble color for the current theme. */
    static int incoming_color(Context c)
    {
        return ChatUI.color(c, ChatUI.night(c) ? R.color.chat_incoming_dark : R.color.chat_incoming);
    }

    /**
     * Writes "Name <middle dot> abc123" into the label. The holders write the label as
     * "Name / abc123" (or "Name" only); this keeps the text and only styles it.
     */
    static void style_peer_label(TextView label, String pubkey, int name_color, int meta_color)
    {
        try
        {
            final String raw = String.valueOf(label.getText());
            final String short_id = ChatUI.shortPeerId(pubkey);
            String name = raw;
            final int slash = raw.lastIndexOf(" / ");
            if (slash > 0)
            {
                name = raw.substring(0, slash);
            }
            else if ((short_id.length() > 0) && raw.endsWith(" \u00B7 " + short_id))
            {
                // already styled by an earlier bind: take the name part only
                name = raw.substring(0, raw.length() - (" \u00B7 " + short_id).length());
            }
            final SpannableStringBuilder text = new SpannableStringBuilder(name);
            text.setSpan(new ForegroundColorSpan(name_color), 0, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), 0, name.length(),
                         Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if ((short_id.length() > 0) && (!"-1".equals(pubkey)))
            {
                final int start = text.length();
                text.append(" \u00B7 ").append(short_id);
                text.setSpan(new ForegroundColorSpan(meta_color), start, text.length(),
                             Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                text.setSpan(new RelativeSizeSpan(SHORT_ID_SIZE), start, text.length(),
                             Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            label.setText(text);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Time line of an incoming group message: "[count] <dot> 10:01".
     * Teal dot = received directly, amber dot = synced through other peers.
     */
    static CharSequence delivery_time(Context c, String time, boolean synced, int confirmations)
    {
        final SpannableStringBuilder text = new SpannableStringBuilder();
        try
        {
            if (synced && (confirmations > 0))
            {
                text.append(String.valueOf(confirmations)).append(' ');
            }
            final GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(ChatUI.color(c, synced ? R.color.chat_delivery_synced : R.color.chat_delivery_direct));
            final int size = ChatUI.dp(c, DOT_DP);
            dot.setBounds(0, 0, size, size);
            final int start = text.length();
            text.append(' ');
            text.setSpan(new ImageSpan(dot, ImageSpan.ALIGN_BASELINE), start, start + 1,
                         Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.append(' ');
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        text.append(time);
        return text;
    }
}
