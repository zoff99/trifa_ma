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
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.l4digital.fastscroll.FastScroller;
import com.mikepenz.fontawesome_typeface_library.FontAwesome;
import com.mikepenz.iconics.IconicsDrawable;
import com.zoffcc.applications.sorm.ConferenceDB;
import com.zoffcc.applications.sorm.FriendList;
import com.zoffcc.applications.sorm.GroupDB;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.CombinedFriendsAndConferences.COMBINED_IS_CONFERENCE;
import static com.zoffcc.applications.trifa.CombinedFriendsAndConferences.COMBINED_IS_FRIEND;
import static com.zoffcc.applications.trifa.CombinedFriendsAndConferences.COMBINED_IS_GROUP;
import static com.zoffcc.applications.trifa.CombinedFriendsAndConferences.COMBINED_IS_SEPARATOR;
import static com.zoffcc.applications.trifa.HelperGeneric.dp2px;
import static com.zoffcc.applications.trifa.HelperGeneric.is_nightmode_active;

public class FriendlistAdapter extends RecyclerView.Adapter implements FastScroller.SectionIndexer
{

    // ---- named constants (extracted from inline magic numbers) ----
    // the section headers ("Pinned", "Friends and groups")
    private static final int ROW_PAD_H_DP = 15;
    private static final int LABEL_PAD_TOP_DP = 12;
    private static final int LABEL_PAD_BOTTOM_DP = 4;
    private static final float LABEL_TEXT_SP = 11f;
    private static final float LABEL_LETTER_SPACING = 0.03f;

    private static final String TAG = "trifa.FriendlistAdapter";

    private static final int VIEW_TYPE_SEPARATOR = 1000;

    private final List<CombinedFriendsAndConferences> friendlistitems;
    private Context context;
    private List<CombinedFriendsAndConferences> all_items;
    private String current_filter = "";

    private boolean bulk_update_in_progress = false;
    private List<CombinedFriendsAndConferences> bulk_update_old_visible = null;

    // non-null change payload -> DefaultItemAnimator rebinds the row in place (no cross-fade,
    // the item view is never detached, so touches/clicks in progress survive the update)
    private static final Object CHANGE_PAYLOAD = new Object();

    /** A section header row: "Pinned" or "Friends and groups". The view is the label itself. */
    public static class SeparatorViewHolder extends RecyclerView.ViewHolder
    {
        public SeparatorViewHolder(View itemView)
        {
            super(itemView);
        }

        void bind(CombinedFriendsAndConferences item)
        {
            try
            {
                if (item.separator_kind == CombinedFriendsAndConferences.SEPARATOR_PINNED)
                {
                    ((TextView) itemView).setText(R.string.friend_list_pinned);
                }
                else
                {
                    ((TextView) itemView).setText(R.string.main_list_section_others);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }

    public FriendlistAdapter(Context context, List<CombinedFriendsAndConferences> items)
    {
        // Log.i(TAG, "FriendlistAdapter");

        this.friendlistitems = items;
        this.all_items = new ArrayList<>();
        this.context = context;
    }

    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType)
    {
        // Log.i(TAG, "onCreateViewHolder");

        View view = null;
        switch (viewType)
        {
            case VIEW_TYPE_SEPARATOR:
                return new SeparatorViewHolder(buildPinnedSeparatorView(parent.getContext()));

            case CombinedFriendsAndConferences_model.ITEM_IS_FRIEND:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.friend_list_entry, parent, false);
                return new FriendListHolder(view, this.context);

            case CombinedFriendsAndConferences_model.ITEM_IS_GROUP:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.friend_list_conf_entry, parent,
                                                                        false);
                return new GroupListHolder(view, this.context);

            case CombinedFriendsAndConferences_model.ITEM_IS_CONFERENCE:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.friend_list_conf_entry, parent,
                                                                        false);
                return new ConferenceListHolder(view, this.context);
        }

        // TODO: should never get here!?
        view = LayoutInflater.from(parent.getContext()).inflate(R.layout.friend_list_entry, parent, false);
        return new FriendListHolder(view, this.context);
    }

    @Override
    public int getItemViewType(int position)
    {
        CombinedFriendsAndConferences my_item = this.friendlistitems.get(position);

        if (my_item.is_friend == COMBINED_IS_SEPARATOR)
        {
            return VIEW_TYPE_SEPARATOR;
        }
        else if (my_item.is_friend == COMBINED_IS_FRIEND)
        {
            return CombinedFriendsAndConferences_model.ITEM_IS_FRIEND;
        }
        else if (my_item.is_friend == COMBINED_IS_GROUP)
        {
            return CombinedFriendsAndConferences_model.ITEM_IS_GROUP;
        }
        else // is conference
        {
            return CombinedFriendsAndConferences_model.ITEM_IS_CONFERENCE;
        }
    }

    @Override
    public void onBindViewHolder(RecyclerView.ViewHolder holder, int position)
    {
        // Log.i(TAG, "onBindViewHolder:position=" + position);

        if (holder instanceof SeparatorViewHolder)
        {
            try
            {
                ((SeparatorViewHolder) holder).bind(this.friendlistitems.get(position));
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            return;
        }

        try
        {
            CombinedFriendsAndConferences fl2 = this.friendlistitems.get(position);
            // Log.i(TAG, "onBindViewHolder:fl2=" + fl2);

            int type = getItemViewType(position);
            // Log.i(TAG, "onBindViewHolder:type=" + type);

            switch (type)
            {
                case CombinedFriendsAndConferences_model.ITEM_IS_FRIEND:
                    // Log.i(TAG, "onBindViewHolder:ITEM_IS_FRIEND");
                    ((FriendListHolder) holder).bindFriendList(fl2.friend_item);
                    break;
                case CombinedFriendsAndConferences_model.ITEM_IS_CONFERENCE:
                    // Log.i(TAG, "onBindViewHolder:ITEM_IS_CONFERENCE");
                    ((ConferenceListHolder) holder).bindFriendList(fl2.conference_item);
                    break;
                case CombinedFriendsAndConferences_model.ITEM_IS_GROUP:
                    // Log.i(TAG, "onBindViewHolder:ITEM_IS_GROUP");
                    ((GroupListHolder) holder).bindFriendList(fl2.group_item);
                    break;
            }

            MainListUI.decorate(holder.itemView, type, MainListSelection.is_selected(item_key(fl2)));
        }
        catch (Exception e)
        {
            Log.i(TAG, "onBindViewHolder:EE1:" + e.getMessage());
            e.printStackTrace();
            show_bind_error(holder);
        }
    }

    /** A row could not be drawn: show an error in this row, the rest of the list still works. */
    private static void show_bind_error(final RecyclerView.ViewHolder holder)
    {
        try
        {
            // each type of row has its own holder, a wrong cast here would crash the app
            if (holder instanceof FriendListHolder)
            {
                ((FriendListHolder) holder).bindFriendList(null);
            }
            else if (holder instanceof GroupListHolder)
            {
                ((GroupListHolder) holder).bindFriendList(null);
            }
            else if (holder instanceof ConferenceListHolder)
            {
                ((ConferenceListHolder) holder).bindFriendList(null);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "show_bind_error:EE:" + e.getMessage());
        }
    }

    @Override
    public int getItemCount()
    {
        if (this.friendlistitems != null)
        {
            return this.friendlistitems.size();
        }
        else
        {
            return 0;
        }
    }

    public CombinedFriendsAndConferences getItem(int position)
    {
        return this.friendlistitems.get(position);
    }

    public void add_item(CombinedFriendsAndConferences new_item)
    {
        try
        {
            this.all_items.add(new_item);
            if (matchesFilter(new_item))
            {
                this.friendlistitems.add(new_item);
                if (!bulk_update_in_progress)
                {
                    this.notifyItemInserted(this.friendlistitems.size() - 1);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "add_item:EE:" + e.getMessage());
        }
    }

    public void clear_items()
    {
        this.all_items.clear();
        this.friendlistitems.clear();
        if (!bulk_update_in_progress)
        {
            this.notifyDataSetChanged();
        }
    }

    public boolean update_item(CombinedFriendsAndConferences new_item_combined, int is_friend)
    {
        boolean found_item = false;
        // freeze the currently visible state BEFORE replacing the item below,
        // so the diff can see that this row's content changed
        List<CombinedFriendsAndConferences> old_visible = snapshot_visible();
        try
        {
            Iterator it = this.all_items.iterator(); // Changed from friendlistitems to all_items
            while (it.hasNext())
            {
                CombinedFriendsAndConferences f_combined = (CombinedFriendsAndConferences) it.next();
                if (is_friend == COMBINED_IS_FRIEND)
                {
                    if (f_combined.is_friend == COMBINED_IS_FRIEND)
                    {
                        FriendList f = f_combined.friend_item;
                        FriendList new_item = new_item_combined.friend_item;
                        if (f.tox_public_key_string.compareTo(new_item.tox_public_key_string) == 0)
                        {
                            found_item = true;
                            f_combined.friend_item = new_item; // Update the internal item directly
                            break;
                        }
                    }
                }
                else if (is_friend == COMBINED_IS_GROUP)
                {
                    if (f_combined.is_friend == COMBINED_IS_GROUP)
                    {
                        GroupDB f = f_combined.group_item;
                        GroupDB new_item = new_item_combined.group_item;
                        if (f.group_identifier.compareTo(new_item.group_identifier) == 0)
                        {
                            found_item = true;
                            f_combined.group_item = new_item;
                            break;
                        }
                    }
                }
                else
                { // is conference
                    if (f_combined.is_friend == COMBINED_IS_CONFERENCE)
                    {
                        ConferenceDB f = f_combined.conference_item;
                        ConferenceDB new_item = new_item_combined.conference_item;
                        if (f.conference_identifier.compareTo(new_item.conference_identifier) == 0)
                        {
                            found_item = true;
                            f_combined.conference_item = new_item;
                            break;
                        }
                    }
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "update_item:EE:" + e.getMessage());
        }

        if (found_item)
        {
            // re-apply filter after an item changes (e.g., a friend renames themselves),
            // but only notify the rows that actually changed instead of refreshing everything
            rebuild_visible_and_diff(old_visible, false);
        }
        return found_item;
    }

    /** Only call this on the UI thread. */
    void redraw_all_rows()
    {
        try
        {
            for (int i = 0; i < this.friendlistitems.size(); i++)
            {
                final CombinedFriendsAndConferences item = this.friendlistitems.get(i);
                if ((item != null) && (item.is_friend != COMBINED_IS_SEPARATOR))
                {
                    notifyItemChanged(i, CHANGE_PAYLOAD);
                }
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "redraw_all_rows:EE:" + e.getMessage());
        }
    }

    @Override
    public String getSectionText(int position)
    {
        try
        {
            final CombinedFriendsAndConferences item = this.friendlistitems.get(position);
            if (item == null)
            {
                return " ";
            }

            String name = null;
            if (item.is_friend == COMBINED_IS_FRIEND)
            {
                if (item.friend_item != null)
                {
                    // same precedence as the row itself: alias first, then name
                    name = item.friend_item.alias_name;
                    if (name == null || name.trim().length() == 0)
                    {
                        name = item.friend_item.name;
                    }
                }
            }
            else if (item.is_friend == COMBINED_IS_GROUP)
            {
                if (item.group_item != null)
                {
                    name = item.group_item.name;
                }
            }
            else if (item.is_friend == COMBINED_IS_CONFERENCE)
            {
                if (item.conference_item != null)
                {
                    name = item.conference_item.name;
                }
            }

            if (name == null)
            {
                return " ";
            }

            name = name.trim();
            if (name.length() == 0)
            {
                return " ";
            }

            // keep the bubble small: cut long names and mark them with "..."
            final int max_chars = 14;
            if (name.length() > max_chars)
            {
                int cut = max_chars;
                // do not cut in the middle of an emoji (surrogate pair)
                if (Character.isHighSurrogate(name.charAt(cut - 1)))
                {
                    cut = cut - 1;
                }
                return name.substring(0, cut) + "...";
            }

            return name;
        }
        catch (Exception e)
        {
            // a bubble must never crash scrolling (e.g. position out of range)
            return " ";
        }
    }

    public void setFilter(String filter)
    {
        this.current_filter = filter;
        filterList();
    }

    private void filterList()
    {
        rebuild_visible_and_diff(snapshot_visible(), false);
    }

    // stable identity of a row across list rebuilds: type + public key / conference id / group id.
    // the section header rows have their own fixed keys (there are at most two).
    static String item_key(CombinedFriendsAndConferences item)
    {
        if (item == null)
        {
            return "null";
        }
        if (item.is_friend == COMBINED_IS_SEPARATOR)
        {
            // there can be two section headers, each has its own key
            return "separator:" + item.separator_kind;
        }
        if (item.is_friend == COMBINED_IS_FRIEND)
        {
            if (item.friend_item != null && item.friend_item.tox_public_key_string != null)
            {
                return "friend:" + item.friend_item.tox_public_key_string;
            }
        }
        else if (item.is_friend == COMBINED_IS_GROUP)
        {
            if (item.group_item != null && item.group_item.group_identifier != null)
            {
                return "group:" + item.group_item.group_identifier;
            }
        }
        else if (item.is_friend == COMBINED_IS_CONFERENCE)
        {
            if (item.conference_item != null && item.conference_item.conference_identifier != null)
            {
                return "conference:" + item.conference_item.conference_identifier;
            }
        }
        // defensive fallback: treat as unique per object (behaves like a full refresh for this row)
        return "item:@" + System.identityHashCode(item);
    }

    // the model object a row renders. update_item()/rebuilds replace it with a fresh deep_copy,
    // so reference inequality means "this row must be re-bound" (unread counts etc. are read at bind time).
    private static Object inner_item(CombinedFriendsAndConferences item)
    {
        if (item == null)
        {
            return null;
        }
        if (item.is_friend == COMBINED_IS_FRIEND)
        {
            return item.friend_item;
        }
        if (item.is_friend == COMBINED_IS_GROUP)
        {
            return item.group_item;
        }
        if (item.is_friend == COMBINED_IS_CONFERENCE)
        {
            return item.conference_item;
        }
        return null;










    }

    // shallow copies of the visible rows: freezes the old inner-object references and order,
    // so later in-place changes to the live wrappers are still detected by the diff.
    private List<CombinedFriendsAndConferences> snapshot_visible()
    {
        List<CombinedFriendsAndConferences> snapshot = new ArrayList<>(this.friendlistitems.size());
        for (CombinedFriendsAndConferences item : this.friendlistitems)
        {
            CombinedFriendsAndConferences copy = new CombinedFriendsAndConferences();
            copy.id = item.id;
            copy.is_friend = item.is_friend;
            // the kind of a section header: without it the diff takes the
            // "Pinned" header for a new row on every update, and it blinks
            copy.separator_kind = item.separator_kind;
            copy.friend_item = item.friend_item;
            copy.conference_item = item.conference_item;
            copy.group_item = item.group_item;
            snapshot.add(copy);
        }
        return snapshot;
    }

    public void begin_bulk_update()
    {
        bulk_update_old_visible = snapshot_visible();
        bulk_update_in_progress = true;
    }

    public void end_bulk_update()
    {
        bulk_update_in_progress = false;
        List<CombinedFriendsAndConferences> old_visible = bulk_update_old_visible;
        bulk_update_old_visible = null;
        // old_visible == null only if end is called without begin (defensive):
        // rebuild_visible_and_diff then falls back to a classic full refresh.
        rebuild_visible_and_diff(old_visible, false);
    }

    // rebuild the visible (filtered + pinned separator) list from all_items and dispatch
    // the minimal set of change/insert/remove/move notifications against old_visible.
    // rows that kept their inner object are not re-bound; replaced rows are re-bound in place.
    private void rebuild_visible_and_diff(List<CombinedFriendsAndConferences> old_visible, final boolean force_rebind)
    {
        final List<CombinedFriendsAndConferences> new_visible = new ArrayList<>(this.all_items.size() + 1);
        if (this.current_filter == null || this.current_filter.isEmpty())
        {
            new_visible.addAll(this.all_items);
        }
        else
        {
            for (CombinedFriendsAndConferences item : this.all_items)
            {
                if (!(matchesFilter(item)))
                {
                    continue;
                }
                new_visible.add(item);

            }
        }
        insertPinnedSeparator(new_visible);

        if (old_visible == null)
        {
            // defensive fallback: no old state known -> classic full refresh
            this.friendlistitems.clear();
            this.friendlistitems.addAll(new_visible);
            this.notifyDataSetChanged();
            return;
        }

        final List<CombinedFriendsAndConferences> old_list = old_visible;
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback()
        {
            @Override
            public int getOldListSize()
            {
                return old_list.size();
            }

            @Override
            public int getNewListSize()
            {
                return new_visible.size();
            }

            @Override
            public boolean areItemsTheSame(int oldItemPosition, int newItemPosition)
            {
                return item_key(old_list.get(oldItemPosition)).equals(item_key(new_visible.get(newItemPosition)));
            }

            @Override
            public boolean areContentsTheSame(int oldItemPosition, int newItemPosition)
            {
                CombinedFriendsAndConferences old_item = old_list.get(oldItemPosition);
                CombinedFriendsAndConferences new_item = new_visible.get(newItemPosition);
                if (old_item.is_friend == COMBINED_IS_SEPARATOR && new_item.is_friend == COMBINED_IS_SEPARATOR)
                {
                    return true;
                }
                if (force_rebind)
                {
                    return false;
                }
                return (old_item.is_friend == new_item.is_friend) && (inner_item(old_item) == inner_item(new_item));










            }

            @Override
            public Object getChangePayload(int oldItemPosition, int newItemPosition)
            {
                // non-null payload: keep the same view holder, re-bind in place, no change animation
                return CHANGE_PAYLOAD;
            }
        }, true);

        this.friendlistitems.clear();
        this.friendlistitems.addAll(new_visible);
        diff.dispatchUpdatesTo(this);
    }

    private boolean matchesFilter(CombinedFriendsAndConferences row)
    {
        if (current_filter == null || current_filter.isEmpty())
        {
            return true;
        }
        String lowerFilter = current_filter.toLowerCase();
        if (row.is_friend == COMBINED_IS_FRIEND)
        {
            if (row.friend_item != null)
            {
                if (row.friend_item.name != null && row.friend_item.name.toLowerCase().contains(lowerFilter))
                {
                    return true;
                }
                if (row.friend_item.alias_name != null && row.friend_item.alias_name.toLowerCase().contains(lowerFilter))
                {
                    return true;
                }
            }
        }
        else if (row.is_friend == COMBINED_IS_CONFERENCE)
        {
            if (row.conference_item != null)
            {
                if (row.conference_item.name != null && row.conference_item.name.toLowerCase().contains(lowerFilter))
                {
                    return true;
                }
            }
        }
        else if (row.is_friend == COMBINED_IS_GROUP)
        {
            if (row.group_item != null)
            {
                if (row.group_item.name != null && row.group_item.name.toLowerCase().contains(lowerFilter))
                {
                    return true;
                }
                if (row.group_item.topic != null && row.group_item.topic.toLowerCase().contains(lowerFilter))
                {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isPinned(CombinedFriendsAndConferences item)
    {
        if (item == null)
        {
            return false;
        }
        if (item.is_friend == COMBINED_IS_FRIEND)
        {
                return item.friend_item != null && item.friend_item.pinned;
        }
        if (item.is_friend == COMBINED_IS_CONFERENCE)
        {
                return item.conference_item != null && item.conference_item.pinned;
        }
        if (item.is_friend == COMBINED_IS_GROUP)
        {
            return item.group_item != null && item.group_item.pinned;
        }
        return false;










    }

    private void insertPinnedSeparator(List<CombinedFriendsAndConferences> visible_items)
    {
        // defensive: remove any existing separator first
        for (int i = visible_items.size() - 1; i >= 0; i--)
        {
            if (!(visible_items.get(i).is_friend == COMBINED_IS_SEPARATOR))
            {
                continue;
            }
            visible_items.remove(i);

        }

        // the pinned rows are always at the top. With pinned rows there is
        // a "Pinned" header above them and a "Friends and groups" header
        // above the other rows. Without pinned rows there are no headers.
        int pinned_count = 0;
        for (int i = 0; i < visible_items.size(); i++)
        {
            if (isPinned(visible_items.get(i)))
            {
                pinned_count++;
            }
            else
            {
                break;
            }
        }
        if (pinned_count == 0)
        {
            return;
        }
        if (pinned_count < visible_items.size())
        {
            CombinedFriendsAndConferences others = new CombinedFriendsAndConferences();
            others.is_friend = COMBINED_IS_SEPARATOR;
            others.separator_kind = CombinedFriendsAndConferences.SEPARATOR_OTHERS;
            visible_items.add(pinned_count, others);   // right below the pinned block
        }
        CombinedFriendsAndConferences pinned = new CombinedFriendsAndConferences();
        pinned.is_friend = COMBINED_IS_SEPARATOR;
        pinned.separator_kind = CombinedFriendsAndConferences.SEPARATOR_PINNED;
        visible_items.add(0, pinned);   // above the pinned block
    }

    /** A section header row: small bold text in the accent color. The text is set in bind(). */
    private View buildPinnedSeparatorView(Context ctx)
    {
        TextView label = new TextView(ctx);
        label.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                                                            ViewGroup.LayoutParams.WRAP_CONTENT));
        label.setTextSize(LABEL_TEXT_SP);
        label.setTextColor(ctx.getResources().getColor(R.color.main_list_accent));
        label.setTypeface(label.getTypeface(), Typeface.BOLD);
        label.setAllCaps(true);
        label.setLetterSpacing(LABEL_LETTER_SPACING);
        label.setPadding((int) dp2px(ROW_PAD_H_DP), (int) dp2px(LABEL_PAD_TOP_DP), (int) dp2px(ROW_PAD_H_DP),
                         (int) dp2px(LABEL_PAD_BOTTOM_DP));
        return label;
    }

    // true if both entries refer to the same friend/conference/group (or both are the separator).
    // used by the swipe callback to verify that a live list rebuild did not swap another
    // item into the swiped row while the gesture was running.
    public static boolean same_item(CombinedFriendsAndConferences a, CombinedFriendsAndConferences b)
    {
        return item_key(a).equals(item_key(b));
    }

    // ---- multi select helpers (the selection itself lives in MainListSelection) ----

    // rebind all visible rows, so they show the current selection state
    public void refresh_selection_look()
    {
        try
        {
            if (this.friendlistitems.size() > 0)
            {
                this.notifyItemRangeChanged(0, this.friendlistitems.size(), CHANGE_PAYLOAD);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // keys of all rows the user can currently see, without the separator
    public List<String> visible_item_keys()
    {
        final List<String> keys = new ArrayList<>(this.friendlistitems.size());
        for (CombinedFriendsAndConferences item : this.friendlistitems)
        {
            if ((item != null) && (item.is_friend != COMBINED_IS_SEPARATOR))
            {
                keys.add(item_key(item));
            }
        }
        return keys;
    }

    // position of the visible row with this key, or -1 if it is not visible
    public int position_of_key(String key)
    {
        for (int i = 0; i < this.friendlistitems.size(); i++)
        {
            if (item_key(this.friendlistitems.get(i)).equals(key))
            {
                return i;
            }
        }
        return -1;
    }

    // the list entries for the given keys. looks in all_items, so selected
    // rows that are hidden by the search filter are found too.
    public List<CombinedFriendsAndConferences> items_for_keys(List<String> keys)
    {
        final List<CombinedFriendsAndConferences> found = new ArrayList<>();
        for (CombinedFriendsAndConferences item : this.all_items)
        {
            if ((item != null) && keys.contains(item_key(item)))
            {
                found.add(item);
            }
        }
        return found;
    }

    // swipe pin/unpin step 1: temporarily remove the swiped row from the visible list.
    // RecyclerView detaches the row view after the remove animation, which makes
    // ItemTouchHelper reset all swipe visuals (so no swipe background can get stuck).
    // step 2 is the normal rebuild (sort_items / bulk update): its keyed diff then
    // re-inserts the item at its new position with a clean insert animation.
    public void swipe_remove_visible(int position)
    {
        if ((position >= 0) && (position < this.friendlistitems.size()))
        {
            this.friendlistitems.remove(position);
            this.notifyItemRemoved(position);
        }
    }

    public void sort_items()
    {
        try
        {
            java.util.Comparator<CombinedFriendsAndConferences> comparator = new java.util.Comparator<CombinedFriendsAndConferences>()
            {
                @Override
                public int compare(CombinedFriendsAndConferences o1, CombinedFriendsAndConferences o2)
                {
                    boolean p1 = false, p2 = false;

                    if (o1.is_friend == COMBINED_IS_FRIEND)
                    {
                        p1 = o1.friend_item.pinned;
                    }
                    else if (o1.is_friend == COMBINED_IS_CONFERENCE)
                    {
                        p1 = o1.conference_item.pinned;
                    }
                    else if (o1.is_friend == COMBINED_IS_GROUP)
                    {
                        p1 = o1.group_item.pinned;
                    }

                    if (o2.is_friend == COMBINED_IS_FRIEND)
                    {
                        p2 = o2.friend_item.pinned;
                    }
                    else if (o2.is_friend == COMBINED_IS_CONFERENCE)
                    {
                        p2 = o2.conference_item.pinned;
                    }
                    else if (o2.is_friend == COMBINED_IS_GROUP)
                    {
                        p2 = o2.group_item.pinned;
                    }

                    if (p1 && !p2)
                    {
                        return -1;
                    }  // o1 pinned, o2 not → o1 first
                    if (!p1 && p2)
                    {
                        return 1;
                    }
                    return 0;









                   // both same → keep original order
                }
            };

            java.util.Collections.sort(this.all_items, comparator);

            if (bulk_update_in_progress)
            {
                // end_bulk_update() will rebuild the visible list and dispatch one diff
                return;
            }

            // rebuild the visible filtered list with minimal notifications.
            // force_rebind=true: this path is used after pin/unpin swipes, where the pinned
            // flag was mutated in place on the existing objects -- refresh all rows like before.
            rebuild_visible_and_diff(snapshot_visible(), true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}