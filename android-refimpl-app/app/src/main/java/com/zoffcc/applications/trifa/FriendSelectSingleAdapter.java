/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2021 Zoff <zoff@zoff.cc>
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
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bumptech.glide.Priority;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.RequestOptions;
import com.l4digital.fastscroll.FastScroller;
import com.mikepenz.fontawesome_typeface_library.FontAwesome;
import com.mikepenz.google_material_typeface_library.GoogleMaterial;
import com.mikepenz.iconics.IconicsDrawable;
import com.zoffcc.applications.sorm.FriendList;
import com.zoffcc.applications.sorm.GroupDB;

import java.util.List;
import java.util.Locale;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperFriend.main_get_friend;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperGeneric.dp2px;
import static com.zoffcc.applications.trifa.HelperGroup.group_identifier_short;
import static com.zoffcc.applications.trifa.HelperRelay.get_pushurl_for_friend;
import static com.zoffcc.applications.trifa.HelperRelay.get_relay_for_friend;
import static com.zoffcc.applications.trifa.Identicon.create_avatar_identicon_for_pubkey;
import static com.zoffcc.applications.trifa.MainActivity.VFS_ENCRYPT;
import static com.zoffcc.applications.trifa.TRIFAGlobals.FRIEND_AVATAR_FILENAME;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VFS_FILE_DIR;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VFS_PREFIX;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE;

public class FriendSelectSingleAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder>
        implements FastScroller.SectionIndexer
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_4 = 4;
    private static final int VALUE_16 = 16;
    private static final int VALUE_12 = 12;
    private static final float SECTION_TEXT_SIZE_SP = 13f;
    // sizes at the default font setting. they grow with the setting "Font size"
    // exactly like the main list (MainListUI): name like the chat text, the rest at half rate.
    private static final float SUB_TEXT_SIZE_SP = 13f;
    private static final float TAG_TEXT_SIZE_SP = 11f;
    // "Online \u00B7 1A2B3C", the same separator as in the chats
    private static final String SHORT_ID_SEPARATOR = " \u00B7 ";


    private static final int VIEW_TYPE_FRIEND = 0;
    private static final int VIEW_TYPE_GROUP = 1;
    private static final int VIEW_TYPE_SEPARATOR = 2;
    private static final int VIEW_TYPE_EMPTY_INFO = 3;

    private final Context context;
    private final List<FriendSelectSingle> datalist;
    private final OnEntrySelectedListener listener;

    // the row the user picked. it gets the check circle and the tint.
    private FriendSelectSingle selected_entry = null;

    public interface OnEntrySelectedListener
    {
        void onEntrySelected(FriendSelectSingle entry);
    }

    public FriendSelectSingleAdapter(@NonNull Context context, @NonNull List<FriendSelectSingle> input_datalist,
                                     @Nullable OnEntrySelectedListener listener)
    {
        this.context = context;
        this.datalist = input_datalist;
        this.listener = listener;
        setHasStableIds(false);
    }

    // ------------------------------------------------------------------
    // view holders
    // ------------------------------------------------------------------
    private static class EntryViewHolder extends RecyclerView.ViewHolder
    {
        TextView textViewName;
        de.hdodenhof.circleimageview.CircleImageView avatar;
        ImageView f_status_icon;
        ImageView f_relay_icon;      // friend layout only
        TextView f_group_subtext;    // group layout only
        TextView f_sub_text;         // friend layout only: "Online" / "Offline"
        TextView f_group_type_badge; // group layout only: the "Group" tag
        View f_select_check;

        EntryViewHolder(@NonNull View itemView)
        {
            super(itemView);
            textViewName = itemView.findViewById(R.id.textViewName);
            avatar = (de.hdodenhof.circleimageview.CircleImageView) itemView.findViewById(R.id.f_avatar_icon);
            f_status_icon = (ImageView) itemView.findViewById(R.id.f_status_icon);
            f_relay_icon = (ImageView) itemView.findViewById(R.id.f_relay_icon);
            f_group_subtext = (TextView) itemView.findViewById(R.id.f_group_subtext);
            f_sub_text = (TextView) itemView.findViewById(R.id.f_sub_text);
            f_group_type_badge = (TextView) itemView.findViewById(R.id.f_group_type_badge);
            f_select_check = itemView.findViewById(R.id.f_select_check);
        }
    }

    private static class SeparatorViewHolder extends RecyclerView.ViewHolder
    {
        SeparatorViewHolder(@NonNull View itemView)
        {
            super(itemView);
        }
    }

    private static class EmptyInfoViewHolder extends RecyclerView.ViewHolder
    {
        ImageView icon;
        TextView text;

        EmptyInfoViewHolder(@NonNull View itemView)
        {
            super(itemView);
            icon = (ImageView) itemView.findViewById(R.id.empty_info_icon);
            text = (TextView) itemView.findViewById(R.id.empty_info_text);
        }
    }

    // ------------------------------------------------------------------
    // adapter basics
    // ------------------------------------------------------------------
    @Override
    public int getItemCount()
    {
        return (datalist != null) ? datalist.size() : 0;
    }

    @Override
    public int getItemViewType(int position)
    {
        final int type = datalist.get(position).getType();

        if (type == FriendSelectSingle.TYPE_EMPTY_INFO)
        {
            return VIEW_TYPE_EMPTY_INFO;
        }
        else if (type == FriendSelectSingle.TYPE_SEPARATOR)
        {
            return VIEW_TYPE_SEPARATOR;
        }
        else if (type == FriendSelectSingle.TYPE_NGC_GROUP)
        {
            return VIEW_TYPE_GROUP;
        }
        return VIEW_TYPE_FRIEND;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType)
    {
        final LayoutInflater inflater = LayoutInflater.from(parent.getContext());

        if (viewType == VIEW_TYPE_EMPTY_INFO)
        {
            return new EmptyInfoViewHolder(inflater.inflate(R.layout.friend_select_single_empty_info_view,
                                                            parent, false));
        }
        else if (viewType == VIEW_TYPE_SEPARATOR)
        {
            // placeholder, real content is built in onBindViewHolder (label differs per section)
            final LinearLayout container = new LinearLayout(parent.getContext());
            container.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            container.setOrientation(LinearLayout.VERTICAL);
            return new SeparatorViewHolder(container);
        }
        else if (viewType == VIEW_TYPE_GROUP)
        {
            return new EntryViewHolder(inflater.inflate(R.layout.friend_select_single_group_list_item_view,
                                                        parent, false));
        }

        return new EntryViewHolder(inflater.inflate(R.layout.friend_select_single_single_list_item_view_custom,
                                                    parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position)
    {
        final FriendSelectSingle entry = datalist.get(position);

        if (holder instanceof EmptyInfoViewHolder)
        {
            final EmptyInfoViewHolder e = (EmptyInfoViewHolder) holder;
            e.text.setText(entry.getName());
            try
            {
                final Drawable info_icon = new IconicsDrawable(context).
                        icon(GoogleMaterial.Icon.gmd_info_outline).
                        color(context.getResources().getColor(R.color.friend_list_text_color)).sizeDp(32);
                e.icon.setImageDrawable(info_icon);
            }
            catch (Exception ignored)
            {
            }
            e.itemView.setOnClickListener(null);
            e.itemView.setClickable(false);
            return;
        }

        if (holder instanceof SeparatorViewHolder)
        {
            final LinearLayout container = (LinearLayout) holder.itemView;
            container.removeAllViews();
            container.addView(build_separator_view(entry.getName()));
            return;
        }

        final EntryViewHolder h = (EntryViewHolder) holder;
        h.textViewName.setText(entry.getName());

        if (getItemViewType(position) == VIEW_TYPE_GROUP)
        {
            bind_group(h, entry);
        }
        else
        {
            bind_friend(h, entry.friend_item);
            bind_friend_sub_text(h, entry);
        }
        bind_selection(h, entry);
        apply_text_sizes(h);

        h.itemView.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                if (listener == null)
                {
                    return;
                }
                final int pos = h.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION)
                {
                    return;
                }
                final FriendSelectSingle clicked = datalist.get(pos);
                if ((clicked.getType() == FriendSelectSingle.TYPE_SEPARATOR) ||
                    (clicked.getType() == FriendSelectSingle.TYPE_EMPTY_INFO))
                {
                    return;
                }
                listener.onEntrySelected(clicked);
            }
        });
    }

    /** fastscroller bubble text */
    @NonNull
    @Override
    public CharSequence getSectionText(int position)
    {
        try
        {
            final FriendSelectSingle e = datalist.get(position);
            if (e.section_text != null)
            {
                return e.section_text;
            }
        }
        catch (Exception ignored)
        {
        }
        return " ";
    }

    // ------------------------------------------------------------------
    // friend row
    // ------------------------------------------------------------------
    private void bind_friend(@NonNull EntryViewHolder holder, @Nullable FriendList fl)
    {
        if (fl == null)
        {
            holder.f_status_icon.setVisibility(View.INVISIBLE);
            holder.f_relay_icon.setVisibility(View.INVISIBLE);
            return;
        }

        final de.hdodenhof.circleimageview.CircleImageView avatar = holder.avatar;
        final Drawable d_lock = new IconicsDrawable(context).
                icon(FontAwesome.Icon.faw_lock).color(context.getResources().
                getColor(R.color.colorPrimaryDark)).sizeDp(80);

        // ------ now fill with data ------
        avatar.setImageDrawable(d_lock);
        try
        {
            if (VFS_ENCRYPT)
            {
                boolean need_create_identicon = true;

                info.guardianproject.iocipher.File f1 = null;
                try
                {
                    f1 = new info.guardianproject.iocipher.File(fl.avatar_pathname + "/" + fl.avatar_filename);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                need_create_identicon = load_friend_avatar_from_vfs(fl, avatar, d_lock, need_create_identicon, f1);

                if (need_create_identicon)
                {
                    // no avatar icon? create and use Identicon ------------
                    create_avatar_identicon_for_pubkey(fl.tox_public_key_string);

                    // -- ok, now try to show the avtar icon again --
                    String new_avatar_pathname = VFS_PREFIX + VFS_FILE_DIR + "/" + fl.tox_public_key_string + "/";
                    String new_avatar_filename = FRIEND_AVATAR_FILENAME;
                    f1 = null;
                    try
                    {
                        f1 = new info.guardianproject.iocipher.File(new_avatar_pathname + "/" + new_avatar_filename);
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }

                    load_avatar_or_lock(fl, avatar, d_lock, f1, new_avatar_pathname);
                    // -- ok, now try to show the avtar icon again --
                }
            } // VFS_ENCRYPT -- END --
            else
            {
                java.io.File f1 = null;
                try
                {
                    f1 = new java.io.File(fl.avatar_pathname + "/" + fl.avatar_filename);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                load_avatar_from_file(fl, avatar, d_lock, f1);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        bind_status_dots(holder, fl);
        // ------ now fill with data ------
    }

    /** Part of bind_friend(): loads the friend avatar from the encrypted VFS. */
    private boolean load_friend_avatar_from_vfs(final FriendList fl, final de.hdodenhof.circleimageview.CircleImageView avatar, final Drawable d_lock, boolean need_create_identicon, final info.guardianproject.iocipher.File f1) throws Exception
    {
        if ((f1 != null) && (fl.avatar_pathname != null))
        {
            if (f1.length() > 0)
            {
                final RequestOptions glide_options = new RequestOptions().fitCenter();
                GlideApp.
                        with(avatar.getContext()).
                        load(f1).
                        diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                        placeholder(d_lock).
                        priority(Priority.HIGH).
                        skipMemoryCache(false).
                        apply(glide_options).
                        into(avatar);

                need_create_identicon = false;
            }
            else
            {
                avatar.setImageDrawable(d_lock);
            }
        }
        return need_create_identicon;
    }

    /** Part of bind_friend(): loads the avatar, or shows the lock icon. */
    private void load_avatar_or_lock(final FriendList fl, final de.hdodenhof.circleimageview.CircleImageView avatar, final Drawable d_lock, final info.guardianproject.iocipher.File f1, final String new_avatar_pathname) throws Exception
    {
        if ((f1 != null) && (new_avatar_pathname != null))
        {
            if (f1.length() > 0)
            {
                final RequestOptions glide_options = new RequestOptions().fitCenter();
                GlideApp.
                        with(avatar.getContext()).
                        load(f1).
                        diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                        signature(new com.bumptech.glide.signature.StringSignatureZ(
                        "_avatar_" + new_avatar_pathname + "/" + FRIEND_AVATAR_FILENAME + "_" +
                        fl.avatar_update_timestamp)).
                        placeholder(d_lock).
                        priority(Priority.HIGH).
                        skipMemoryCache(false).
                        apply(glide_options).
                        into(avatar);
            }
            else
            {
                // ok still nothing, show that default "lock" icon
                avatar.setImageDrawable(d_lock);
            }
        }
    }

    /** Part of bind_friend(): loads the avatar from a normal file. */
    private void load_avatar_from_file(final FriendList fl, final de.hdodenhof.circleimageview.CircleImageView avatar, final Drawable d_lock, final java.io.File f1) throws Exception
    {
        if ((f1 != null) && (fl.avatar_pathname != null))
        {
            java.io.FileInputStream fis = new java.io.FileInputStream(f1);

            byte[] byteArray = new byte[(int) f1.length()];
            fis.read(byteArray, 0, (int) f1.length());
            fis.close();

            final RequestOptions glide_options = new RequestOptions().fitCenter();
            GlideApp.
                    with(context).
                    load(byteArray).
                    placeholder(d_lock).
                    diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                    signature(new com.bumptech.glide.signature.StringSignatureZ(
                    "_avatar_" + fl.avatar_pathname + "/" + fl.avatar_filename + "_" +
                    fl.avatar_update_timestamp)).
                    skipMemoryCache(false).
                    apply(glide_options).
                    into(avatar);
        }
    }

    /** Part of bind_friend(): shows the online, relay and push dots of a friend. */
    private void bind_status_dots(final EntryViewHolder holder, final FriendList fl)
    {
        try
        {
            // ------ status dots (friend + relay/push), same semantics as main friend list ------
            holder.f_status_icon.setVisibility(View.VISIBLE);
            holder.f_relay_icon.setVisibility(View.INVISIBLE);

            try
            {
                final String relay_ = get_relay_for_friend(fl.tox_public_key_string);
                FriendList relay_fl = null;

                if (relay_ != null) // friend HAS a relay
                {
                    relay_fl = main_get_friend(tox_friend_by_public_key__wrapper(relay_));
                }

                if (relay_fl != null)
                {
                    if (fl.TOX_CONNECTION_real == TOX_CONNECTION_NONE.value)
                    {
                        holder.f_status_icon.setImageResource(R.drawable.circle_red);
                    }
                    else
                    {
                        holder.f_status_icon.setImageResource(R.drawable.circle_green);
                    }

                    if (relay_fl.TOX_CONNECTION_real == TOX_CONNECTION_NONE.value)
                    {
                        holder.f_relay_icon.setImageResource(R.drawable.circle_red);
                    }
                    else
                    {
                        holder.f_relay_icon.setImageResource(R.drawable.circle_green);
                    }

                    holder.f_status_icon.setVisibility(View.VISIBLE);
                    holder.f_relay_icon.setVisibility(View.VISIBLE);
                }
                else // no relay (or relay not in DB)
                {
                    final String push_url = get_pushurl_for_friend(fl.tox_public_key_string);

                    if ((push_url != null) && (push_url.length() > "https:".length()))
                    {
                        // friend has push support
                        holder.f_relay_icon.setImageResource(R.drawable.circle_orange);
                        holder.f_relay_icon.setVisibility(View.VISIBLE);
                    }

                    if (fl.TOX_CONNECTION == TOX_CONNECTION_NONE.value)
                    {
                        holder.f_status_icon.setImageResource(R.drawable.circle_red);
                    }
                    else
                    {
                        holder.f_status_icon.setImageResource(R.drawable.circle_green);
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // NGC group row: blue rounded card + GROUP badge + monospace name + short id
    // ------------------------------------------------------------------
    private void bind_group(@NonNull EntryViewHolder holder, @NonNull FriendSelectSingle friend_entry)
    {
        final GroupDB g = friend_entry.group_item;

        holder.f_status_icon.setVisibility(View.VISIBLE);

        int privacy_state = ToxVars.TOX_GROUP_PRIVACY_STATE.TOX_GROUP_PRIVACY_STATE_PRIVATE.value;
        if (g != null)
        {
            privacy_state = g.privacy_state;
        }

        final boolean is_public =
                (privacy_state == ToxVars.TOX_GROUP_PRIVACY_STATE.TOX_GROUP_PRIVACY_STATE_PUBLIC.value);

        final Drawable group_icon = new IconicsDrawable(context).
                icon(is_public ? GoogleMaterial.Icon.gmd_public : GoogleMaterial.Icon.gmd_security).
                color(context.getResources().getColor(R.color.icon_colors)).sizeDp(80);
        holder.avatar.setImageDrawable(group_icon);

        if ((g != null) && (g.group_we_left))
        {
            holder.f_status_icon.setImageResource(R.drawable.circle_pink);
        }
        else if (friend_entry.online)
        {
            holder.f_status_icon.setImageResource(R.drawable.circle_green);
        }
        else if ((g != null) && (g.group_active))
        {
            holder.f_status_icon.setImageResource(R.drawable.circle_orange);
        }
        else
        {
            holder.f_status_icon.setImageResource(R.drawable.circle_red);
        }

        // sub text: "Connected" / "Not connected"
        if (holder.f_group_subtext != null)
        {
            String status = context.getString(R.string.picker_sub_not_connected);
            if (friend_entry.online)
            {
                status = context.getString(R.string.picker_sub_connected);
            }
            holder.f_group_subtext.setText(status + SHORT_ID_SEPARATOR + short_id(friend_entry));
        }
    }

    /**
     * the short key, so two friends or groups with the same name can be told apart:
     * the first 6 characters of the friend pubkey or the group id, in upper case.
     * the same short id as in the chats and in the main list.
     */
    static String short_id(@NonNull FriendSelectSingle entry)
    {
        try
        {
            if (entry.getType() == FriendSelectSingle.TYPE_NGC_GROUP)
            {
                return group_identifier_short(entry.pubkey, true);
            }
            return UiFormat.pubkey_short_for_ui(entry.pubkey, HelperGeneric.PUBKEY_SHORT_UI_ID_LEN).toUpperCase(Locale.ENGLISH);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return "";
        }
    }

    /** marks this row as picked (or nothing picked with null) and redraws the list */
    void set_selected(@Nullable FriendSelectSingle entry)
    {
        selected_entry = entry;
        notifyDataSetChanged();
    }

    /** Part of onBindViewHolder(): text sizes from the setting "Font size", like the main list. */
    private void apply_text_sizes(@NonNull EntryViewHolder holder)
    {
        try
        {
            final float other_scale = MainListUI.otherTextScale();
            if (holder.textViewName != null)
            {
                holder.textViewName.setTextSize(TypedValue.COMPLEX_UNIT_SP, MainListUI.nameTextSizeSp());
            }
            if (holder.f_sub_text != null)
            {
                holder.f_sub_text.setTextSize(TypedValue.COMPLEX_UNIT_SP, SUB_TEXT_SIZE_SP * other_scale);
            }
            if (holder.f_group_subtext != null)
            {
                holder.f_group_subtext.setTextSize(TypedValue.COMPLEX_UNIT_SP, SUB_TEXT_SIZE_SP * other_scale);
            }
            if (holder.f_group_type_badge != null)
            {
                holder.f_group_type_badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, TAG_TEXT_SIZE_SP * other_scale);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onBindViewHolder(): check circle and tint for the picked row. */
    private void bind_selection(@NonNull EntryViewHolder holder, @NonNull FriendSelectSingle entry)
    {
        try
        {
            final boolean picked = (selected_entry != null) && (selected_entry == entry);
            if (holder.f_select_check != null)
            {
                if (picked)
                {
                    holder.f_select_check.setVisibility(View.VISIBLE);
                }
                else
                {
                    holder.f_select_check.setVisibility(View.GONE);
                }
            }
            if (picked)
            {
                holder.itemView.setBackgroundColor(context.getResources().getColor(R.color.main_list_selected_tint));
            }
            else
            {
                holder.itemView.setBackgroundColor(Color.TRANSPARENT);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onBindViewHolder(): "Online" / "Offline" under the friend name. */
    private void bind_friend_sub_text(@NonNull EntryViewHolder holder, @NonNull FriendSelectSingle entry)
    {
        try
        {
            if (holder.f_sub_text == null)
            {
                return;
            }
            String status = context.getString(R.string.picker_sub_offline);
            if (entry.online)
            {
                status = context.getString(R.string.picker_sub_online);
            }
            holder.f_sub_text.setText(status + SHORT_ID_SEPARATOR + short_id(entry));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    /** a section title ("Pinned", "Online", "Offline") in the accent color, like the main list */
    private View build_separator_view(String text)
    {
        final TextView label = new TextView(context);
        label.setText(text);
        float section_size = SECTION_TEXT_SIZE_SP;
        try
        {
            section_size = SECTION_TEXT_SIZE_SP * MainListUI.otherTextScale();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, section_size);
        label.setTypeface(label.getTypeface(), Typeface.BOLD);
        try
        {
            label.setTextColor(context.getResources().getColor(R.color.main_list_accent));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        label.setPadding((int) dp2px(VALUE_16), (int) dp2px(VALUE_12), (int) dp2px(VALUE_16), (int) dp2px(VALUE_4));
        return label;
    }
}
