/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2017 Zoff <zoff@zoff.cc>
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
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;

import com.bumptech.glide.Priority;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.RequestOptions;
import com.mikepenz.google_material_typeface_library.GoogleMaterial;
import com.mikepenz.iconics.IconicsDrawable;
import com.mikepenz.materialdrawer.model.AbstractBadgeableDrawerItem;
import com.zoffcc.applications.sorm.FriendList;

import java.util.List;

import static com.zoffcc.applications.trifa.HelperGeneric.StringSignature2;
import static com.zoffcc.applications.trifa.MainActivity.VFS_ENCRYPT;
import static com.zoffcc.applications.trifa.MainActivity.context_s;
import static com.zoffcc.applications.trifa.HelperGeneric.dp2px;
import static com.zoffcc.applications.trifa.TRIFAGlobals.CONFERENCE_CHAT_DRAWER_ICON_CORNER_RADIUS_IN_PX;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

public class ConferenceCustomDrawerPeerItem extends AbstractBadgeableDrawerItem<ConferenceCustomDrawerPeerItem>
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_35 = 35;
    private static final int VALUE_6 = 6;
    private static final int VALUE_10 = 10;

    /** The short public key is drawn a bit smaller than the name. */
    private static final float SHORT_ID_SIZE = 0.85f;

    /** Dark mode only: how far the avatar color is pulled toward the panel color (0..1). */
    private static final float AVATAR_DIM_NIGHT = 0.35f;

    ImageView icon = null;
    String peer_pubkey = null;
    boolean have_avatar_for_pubkey = false;

    ConferenceCustomDrawerPeerItem(boolean have_avatar_for_pubkey, String peer_pubkey)
    {
        this.peer_pubkey = peer_pubkey;
        this.have_avatar_for_pubkey = have_avatar_for_pubkey;
    }

    /** Group participants only: the name to show and the role ("F", "M", "u", "_" or ""). */
    String group_display_name = null;
    String group_role_char = "";

    /** Group participants only: color of the online dot on the right (0 = no dot handling). */
    int group_dot_color = 0;

    ConferenceCustomDrawerPeerItem withGroupDotColor(int dot_color)
    {
        this.group_dot_color = dot_color;
        return this;
    }

    /** Makes this item a group participant row: "Name · abc123", role badge below, letter avatar. */
    ConferenceCustomDrawerPeerItem withGroupPeer(String display_name, String role_char)
    {
        this.group_display_name = display_name;
        this.group_role_char = (role_char == null) ? "" : role_char;
        return this;
    }

    /** Draws the group participant row (sheet 10, participants panel). */
    private void bind_group_peer(View item_view)
    {
        try
        {
            final Context c = item_view.getContext();
            final float density = c.getResources().getDisplayMetrics().density;

            // "Name · abc123": the short key, because names can be the same
            final android.widget.TextView name_view = item_view.findViewById(
                    com.mikepenz.materialdrawer.R.id.material_drawer_name);
            if (name_view != null)
            {
                final android.text.SpannableStringBuilder label =
                        new android.text.SpannableStringBuilder(group_display_name);
                label.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, label.length(),
                              android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                final int meta_start = label.length();
                label.append(" \u00B7 ").append(ChatUI.shortPeerId(peer_pubkey));
                label.setSpan(new android.text.style.ForegroundColorSpan(ChatUI.metadataColor(c)), meta_start,
                              label.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                label.setSpan(new android.text.style.RelativeSizeSpan(SHORT_ID_SIZE), meta_start, label.length(),
                              android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                name_view.setText(label);
            }

            // online dot: the drawer paints a badge background behind the dot (a transparent
            // color counts as "not set" and gives a dark box in dark mode), so remove it
            final android.widget.TextView badge_view = item_view.findViewById(
                    com.mikepenz.materialdrawer.R.id.material_drawer_badge);
            if ((badge_view != null) && (group_dot_color != 0))
            {
                badge_view.setBackground(null);
                badge_view.setTextColor(group_dot_color);
            }

            // role below the name: badge for founder, moderator and observer
            final android.widget.TextView role_view = item_view.findViewById(
                    com.mikepenz.materialdrawer.R.id.material_drawer_description);
            if (role_view != null)
            {
                final CharSequence role_text = role_label(c, density);
                if (role_text == null)
                {
                    // role not known (for example an offline peer we have no data for)
                    role_view.setVisibility(View.GONE);
                }
                else
                {
                    role_view.setVisibility(View.VISIBLE);
                    role_view.setText(role_text);
                    // the theme text color is not made for the dark panel
                    role_view.setTextColor(ChatUI.metadataColor(c));
                }
            }

            // round avatar with the first letter, in the peer color
            if ((!have_avatar_for_pubkey) && (icon != null))
            {
                int peer_color = ChatUI.senderColor(c, peer_pubkey);
                if (ChatUI.night(c))
                {
                    // the bright dark-mode peer colors are too loud in the panel: dim them
                    peer_color = androidx.core.graphics.ColorUtils.blendARGB(peer_color,
                                                                             ChatUI.color(c, R.color.chat_surface),
                                                                             AVATAR_DIM_NIGHT);
                }
                String letter = "?";
                if (group_display_name.trim().length() > 0)
                {
                    letter = group_display_name.trim().substring(0, 1).toUpperCase(java.util.Locale.ROOT);
                }
                icon.setBackground(null);
                icon.setImageDrawable(com.amulyakhare.textdrawable.TextDrawable.builder().beginConfig().
                        textColor(HelperGeneric.isColorDarkBrightness(peer_color) ? Color.WHITE :
                                  Color.parseColor("#DE000000")).
                        bold().endConfig().buildRound(letter, peer_color));
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The role as text with a colored badge (plain text for a normal user, null if unknown). */
    private CharSequence role_label(Context c, float density)
    {
        final int text_res;
        int bg = 0;
        int fg = ChatUI.metadataColor(c);
        Drawable role_icon = null;
        if ("F".equals(group_role_char))
        {
            text_res = R.string.chat_role_founder;
            bg = ChatUI.color(c, R.color.chat_role_founder_bg);
            fg = ChatUI.color(c, R.color.chat_role_founder_fg);
            role_icon = c.getDrawable(R.drawable.chat_ic_role_founder).mutate();
        }
        else if ("M".equals(group_role_char))
        {
            text_res = R.string.chat_role_moderator;
            bg = ChatUI.color(c, R.color.chat_role_moderator_bg);
            fg = ChatUI.color(c, R.color.chat_role_moderator_fg);
            role_icon = c.getDrawable(R.drawable.chat_ic_role_moderator).mutate();
        }
        else if ("_".equals(group_role_char))
        {
            text_res = R.string.chat_role_observer;
            role_icon = c.getDrawable(R.drawable.chat_ic_role_observer).mutate();
        }
        else if ("u".equals(group_role_char))
        {
            // normal user: plain grey text, no badge
            return c.getString(R.string.chat_role_user);
        }
        else
        {
            // unknown role: show nothing instead of guessing
            return null;
        }
        final android.text.SpannableString text = new android.text.SpannableString(c.getString(text_res));
        text.setSpan(new ChatRoleBadgeSpan(bg, fg, role_icon, density), 0, text.length(),
                     android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    @Override
    public void bindView(ViewHolder viewHolder, List payloads)
    {
        super.bindView(viewHolder, payloads);

        Context c = viewHolder.itemView.getContext();
        // Log.i(TAG, "bindView:context=" + c);
        icon = (ImageView) viewHolder.itemView.findViewById(com.mikepenz.materialdrawer.R.id.material_drawer_icon);

        FriendList fl_temp = null;

        try
        {
            if (have_avatar_for_pubkey)
            {
                fl_temp = (FriendList) orma.selectFromFriendList().
                    tox_public_key_stringEq(peer_pubkey).get(0);

                if (VFS_ENCRYPT)
                {
                    info.guardianproject.iocipher.File f1 = null;
                    try
                    {
                        f1 = new info.guardianproject.iocipher.File(
                            fl_temp.avatar_pathname + "/" + fl_temp.avatar_filename);
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }

                    if ((f1 != null) && (fl_temp.avatar_pathname != null))
                    {
                        if (f1.length() > 0)
                        {
                            icon.setVisibility(View.VISIBLE);
                            icon.setPadding((int) dp2px(2), (int) dp2px(2), (int) dp2px(2), (int) dp2px(2));
                            LinearLayout.LayoutParams parameter = new LinearLayout.LayoutParams((int) dp2px(VALUE_35),
                                                                                                (int) dp2px(VALUE_35));
                            parameter.setMargins(parameter.leftMargin, (int) dp2px(VALUE_6), (int) dp2px(VALUE_10),
                                                 (int) dp2px(0)); // left, top, right, bottom
                            icon.setLayoutParams(parameter);

                            // --------------------
                            icon.setBackgroundResource(R.drawable.bg_circular_border);
                            // --------------------

                            final RequestOptions glide_options = new RequestOptions().
                                fitCenter().
                                circleCrop();

                            GlideApp.
                                with(c).
                                load(f1).
                                diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                                signature(StringSignature2(
                                    "_conf_avatar_" + fl_temp.avatar_pathname + "/" + fl_temp.avatar_filename + "_" +
                                    fl_temp.avatar_update_timestamp)).
                                priority(Priority.HIGH).
                                placeholder(R.drawable.round_loading_animation).
                                skipMemoryCache(false).
                                apply(glide_options).
                                into(this.icon);
                        }
                    }
                }
            }
        }
        catch (Exception a01)
        {
            a01.printStackTrace();
            have_avatar_for_pubkey = false;
        }

        if (!have_avatar_for_pubkey)
        {
            try
            {
                // Match the chat bubble peer color (ChatUI.senderColor is
                // the master palette); pick a contrasting smiley foreground.
                int peer_color_bg = ChatUI.senderColor(c, peer_pubkey);
                int peer_color_fg = HelperGeneric.isColorDarkBrightness(peer_color_bg) ?
                    Color.WHITE : Color.parseColor("#DE000000");

                final Drawable smiley_face = new IconicsDrawable(context_s).
                    icon(GoogleMaterial.Icon.gmd_sentiment_satisfied).
                    backgroundColor(Color.TRANSPARENT).
                    color(peer_color_fg).sizeDp(70);

                icon.setVisibility(View.VISIBLE);
                icon.setPadding((int) dp2px(0), (int) dp2px(0), (int) dp2px(0), (int) dp2px(0));
                icon.setImageDrawable(smiley_face);

                LinearLayout.LayoutParams parameter = new LinearLayout.LayoutParams((int) dp2px(VALUE_35), (int) dp2px(VALUE_35));
                parameter.setMargins(parameter.leftMargin, (int) dp2px(VALUE_6), (int) dp2px(VALUE_10),
                                     (int) dp2px(0)); // left, top, right, bottom
                icon.setLayoutParams(parameter);

                // we need to do the rounded corner background manually here, to change the color ---------------
                GradientDrawable shape = new GradientDrawable();
                shape.setShape(GradientDrawable.RECTANGLE);
                shape.setSize((int) dp2px(VALUE_35), (int) dp2px(VALUE_35));
                shape.setCornerRadii(
                    new float[]{CONFERENCE_CHAT_DRAWER_ICON_CORNER_RADIUS_IN_PX, CONFERENCE_CHAT_DRAWER_ICON_CORNER_RADIUS_IN_PX, CONFERENCE_CHAT_DRAWER_ICON_CORNER_RADIUS_IN_PX, CONFERENCE_CHAT_DRAWER_ICON_CORNER_RADIUS_IN_PX, CONFERENCE_CHAT_DRAWER_ICON_CORNER_RADIUS_IN_PX, CONFERENCE_CHAT_DRAWER_ICON_CORNER_RADIUS_IN_PX, CONFERENCE_CHAT_DRAWER_ICON_CORNER_RADIUS_IN_PX, CONFERENCE_CHAT_DRAWER_ICON_CORNER_RADIUS_IN_PX});
                shape.setColor(peer_color_bg);
                icon.setBackground(shape);
                // we need to do the rounded corner background manually here, to change the color ---------------
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        if (group_display_name != null)
        {
            bind_group_peer(viewHolder.itemView);
        }
    }
}