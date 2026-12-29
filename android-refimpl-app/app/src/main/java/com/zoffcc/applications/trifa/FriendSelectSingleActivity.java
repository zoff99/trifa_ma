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

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import com.l4digital.fastscroll.FastScrollRecyclerView;
import com.zoffcc.applications.sorm.ConferenceDB;
import com.zoffcc.applications.sorm.FriendList;
import com.zoffcc.applications.sorm.GroupDB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.LinearLayoutManager;

import static com.zoffcc.applications.trifa.HelperGroup.tox_group_by_groupid__wrapper;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_is_connected;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE;

public class FriendSelectSingleActivity extends AppCompatActivity
{
    private static final String TAG = "trifa.FrndSelSingleActy";

    // in the result: no friend was picked, the shared image is for the chat background
    static final String RESULT_USE_AS_BACKGROUND = "use_as_background";

    private static final int BUCKET_PINNED = 0;
    private static final int BUCKET_ONLINE = 1;
    private static final int BUCKET_REST = 2;

    List<FriendSelectSingle> friends_list;

    // true: invite a friend to a conference or group. false: pick who gets a share.
    private boolean invite_mode = false;

    // invite only: the name of the conference or group, or null if not known
    private String invite_target_name = null;

    private FriendSelectSingleAdapter adapter = null;
    // the row the user picked. it is only returned when the confirm button is pressed.
    private FriendSelectSingle picked_entry = null;

    // search: the full list (with section titles), so the shown list can be filtered and restored
    private final List<FriendSelectSingle> all_entries = new ArrayList<>();
    private boolean search_open = false;

    // what is shared (share only), filled by SharePreview in ShareActivity
    private int share_kind = SharePreview.KIND_NONE;
    private int share_count = 0;
    private String share_title = null;
    private long share_bytes = SharePreview.BYTES_UNKNOWN;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.friend_select_single_layout);
        setup_app_bar();
        setup_share_preview();
        setup_background_row();

        Log.i(TAG, "onCreate:001");

        final Bundle extras = getIntent().getExtras();
        final int also_offline_friends = (extras != null) ? extras.getInt("offline", 0) : 0;
        final int also_ngc_groups = (extras != null) ? extras.getInt("ngc_groups", 0) : 0;

        Log.i(TAG, "onCreate:also_ngc_groups=" + also_ngc_groups);

        List<FriendList> fl = null;
        try
        {
            if (also_offline_friends == 1)
            {
                fl = DBHelperFriend.__db__list_friends_by_relay_not_sorted_pin_online_silent(true);
            }
            else
            {
                fl = DBHelperFriend.__db__list_friends_by_relay_not_conn_not_sorted_pin_online(true, 0);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        List<GroupDB> gr = null;
        if (also_ngc_groups == 1)
        {
            try
            {
                gr = DBHelperGroup.__db__list_groups_sorted_pin_active_silent_name();
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        Log.i(TAG, "onCreate:002:fl.size()=" + ((fl != null) ? fl.size() : -1));
        Log.i(TAG, "onCreate:002:gr.size()=" + ((gr != null) ? gr.size() : -1));

        final List<FriendSelectSingle> entries = new ArrayList<>();

        build_selectable_entries(fl, gr, entries);

        show_entries_or_hint(also_offline_friends, also_ngc_groups, fl, gr, entries);

        if (entries.size() > 0)
        {
            setup_search();
        }
    }

    /** Part of onCreate(): builds the list of friends and groups to pick from. */
    private void build_selectable_entries(final List<FriendList> fl, final List<GroupDB> gr, final List<FriendSelectSingle> entries)
    {
        try
        {
            // ------------- friends -------------
            if (fl != null)
            {
                for (FriendList f : fl)
                {
                    final String display_name = ((f.alias_name != null) && (f.alias_name.length() > 0))
                            ? f.alias_name : f.name;

                    final FriendSelectSingle entry = new FriendSelectSingle(display_name, f.tox_public_key_string,
                                                                            FriendSelectSingle.TYPE_FRIEND);
                    entry.friend_item = f;
                    entry.pinned = f.pinned;
                    entry.online = (f.TOX_CONNECTION_real != TOX_CONNECTION_NONE.value);
                    entry.section_text = bubble_char(display_name);
                    entries.add(entry);
                }
            }

            // ------------- ngc groups -------------
            if (gr != null)
            {
                for (GroupDB g : gr)
                {
                    final FriendSelectSingle entry = new FriendSelectSingle(g.name, g.group_identifier,
                                                                            FriendSelectSingle.TYPE_NGC_GROUP);
                    entry.group_item = g;
                    entry.pinned = g.pinned;
                    entry.online = is_group_connected_for_selection(g);
                    entry.section_text = bubble_char(g.name);
                    entries.add(entry);
                }
            }

            // ------------- ordering: pinned -> online friends / connected groups -> rest -------------
            // stable sort, so the DB ordering is kept inside each bucket
            Collections.sort(entries, new Comparator<FriendSelectSingle>()
            {
                @Override
                public int compare(FriendSelectSingle a, FriendSelectSingle b)
                {
                    return selection_bucket(a) - selection_bucket(b);
                }
            });

            // ------------- section headers -------------
            friends_list = new ArrayList<>();
            int last_bucket = -1;
            for (FriendSelectSingle e : entries)
            {
                final int bucket = selection_bucket(e);
                if (bucket != last_bucket)
                {
                    if (bucket == BUCKET_PINNED)
                    {
                        friends_list.add(FriendSelectSingle.separator(getString(R.string.picker_section_pinned)));
                    }
                    else if (bucket == BUCKET_ONLINE)
                    {
                        friends_list.add(FriendSelectSingle.separator(getString(R.string.picker_section_online)));
                    }
                    else
                    {
                        friends_list.add(FriendSelectSingle.separator(getString(R.string.picker_section_offline)));
                    }
                    last_bucket = bucket;
                }
                friends_list.add(e);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): shows the list, or a hint when nothing can be picked. */
    private void show_entries_or_hint(final int also_offline_friends, final int also_ngc_groups, final List<FriendList> fl, final List<GroupDB> gr, final List<FriendSelectSingle> entries)
    {
        try
        {
            // ------------- nothing selectable? show an explanation instead of closing -------------
            if (entries.size() < 1)
            {
                friends_list.add(FriendSelectSingle.empty_info(
                        build_empty_message(fl, gr, also_offline_friends, also_ngc_groups)));
            }

            final FastScrollRecyclerView listingsView =
                    (FastScrollRecyclerView) findViewById(R.id.friend_select_rv_list);
            listingsView.setLayoutManager(new LinearLayoutManager(this));
            listingsView.setItemAnimator(new DefaultItemAnimator());
            listingsView.setHasFixedSize(true);

            adapter = new FriendSelectSingleAdapter(this, friends_list,
                                                                                    new FriendSelectSingleAdapter.OnEntrySelectedListener()
                                                                                    {
                                                                                        @Override
                                                                                        public void onEntrySelected(FriendSelectSingle entry)
                                                                                        {
                                                                                            pick_entry(entry);
                                                                                        }
                                                                                    });

            // FastScrollRecyclerView.setAdapter() wires the SectionIndexer automatically
            listingsView.setAdapter(adapter);

            Log.i(TAG, "onCreate:010");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): back button, title and the status bar color of the app bar. */
    private void setup_app_bar()
    {
        try
        {
            final Bundle extras = getIntent().getExtras();
            invite_mode = (extras != null) && ((extras.getString("conf_id") != null) || (extras.getString("group_id") != null));

            final TextView title = (TextView) findViewById(R.id.picker_title);
            if (invite_mode)
            {
                invite_target_name = load_invite_target_name(extras);
                if (invite_target_name != null)
                {
                    title.setText(getString(R.string.picker_title_invite_to, invite_target_name));
                }
                else
                {
                    title.setText(R.string.picker_title_invite);
                }
            }
            else
            {
                title.setText(R.string.picker_title_send);
            }

            findViewById(R.id.picker_back).setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    // same as the system back key: nothing picked
                    finish();
                }
            });

            getWindow().setStatusBarColor(getResources().getColor(R.color.main_list_header));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** the name of the conference or group a friend is invited to, or null if not found */
    @Nullable
    private static String load_invite_target_name(Bundle extras)
    {
        String name = null;
        try
        {
            final String conf_id = extras.getString("conf_id");
            final String group_id = extras.getString("group_id");
            if (conf_id != null)
            {
                final List<ConferenceDB> confs = DBHelperConference.__db__list_conferences_by_conference_id(conf_id);
                if ((confs != null) && (confs.size() > 0))
                {
                    name = confs.get(0).name;
                }
            }
            else if (group_id != null)
            {
                final List<GroupDB> groups = DBHelperGroup.__db__list_groups_by_group_id(group_id.toLowerCase(Locale.ENGLISH));
                if ((groups != null) && (groups.size() > 0))
                {
                    name = groups.get(0).name;
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        if ((name == null) || (name.trim().length() == 0) || (name.equals("-1")))
        {
            return null;
        }
        return name.trim();
    }

    /** Part of onCreate(): the card on top that shows what is shared (share only). */
    private void setup_share_preview()
    {
        try
        {
            final Bundle extras = getIntent().getExtras();
            if (invite_mode || (extras == null))
            {
                return;
            }
            share_kind = extras.getInt(SharePreview.EXTRA_KIND, SharePreview.KIND_NONE);
            share_count = extras.getInt(SharePreview.EXTRA_COUNT, 0);
            share_title = extras.getString(SharePreview.EXTRA_TITLE);
            share_bytes = extras.getLong(SharePreview.EXTRA_BYTES, SharePreview.BYTES_UNKNOWN);
            if ((share_kind == SharePreview.KIND_NONE) || (share_count < 1))
            {
                share_kind = SharePreview.KIND_NONE;
                return;
            }

            final ImageView icon = (ImageView) findViewById(R.id.picker_preview_icon);
            final TextView title = (TextView) findViewById(R.id.picker_preview_title);
            final TextView sub = (TextView) findViewById(R.id.picker_preview_sub);

            if (share_kind == SharePreview.KIND_TEXT)
            {
                icon.setImageResource(R.drawable.picker_ic_text);
                title.setText(share_title);
                sub.setText(R.string.picker_preview_text);
            }
            else
            {
                // "1 file, 2.4 MB" or "3 photos, 7.1 MB". the size only if it is known.
                int plural = R.plurals.picker_n_files;
                icon.setImageResource(R.drawable.chat_ic_ft_file);
                if (share_kind == SharePreview.KIND_PHOTOS)
                {
                    plural = R.plurals.picker_n_photos;
                    icon.setImageResource(R.drawable.chat_ic_ft_image);
                }
                final String count_text = getResources().getQuantityString(plural, share_count, share_count);

                String sub_text = count_text;
                if (share_bytes >= 0)
                {
                    sub_text = count_text + ", " + Formatter.formatShortFileSize(this, share_bytes);
                }

                if ((share_count == 1) && (share_title != null) && (share_title.length() > 0))
                {
                    title.setText(share_title);
                    sub.setText(sub_text);
                }
                else
                {
                    // several files: the count is the title, the size goes below
                    title.setText(count_text);
                    if (share_bytes >= 0)
                    {
                        sub.setText(Formatter.formatShortFileSize(this, share_bytes));
                    }
                    else
                    {
                        sub.setVisibility(View.GONE);
                    }
                }
            }

            findViewById(R.id.picker_preview).setVisibility(View.VISIBLE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): the row to use a shared image as chat background (only for one shared image). */
    private void setup_background_row()
    {
        try
        {
            final Bundle extras = getIntent().getExtras();
            if (invite_mode || (extras == null) || (!extras.getBoolean(SharePreview.EXTRA_ONE_IMAGE, false)))
            {
                return;
            }
            if (!PasswordChangeRestart.is_vfs_mounted())
            {
                // the app is not unlocked yet, so the image can not be saved
                return;
            }

            final View row = findViewById(R.id.picker_background_row);
            row.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    // ShareActivity has the image, and opens the next page
                    final Intent result = new Intent();
                    result.putExtra(RESULT_USE_AS_BACKGROUND, true);
                    setResult(RESULT_OK, result);
                    finish();
                }
            });
            row.setVisibility(View.VISIBLE);
            findViewById(R.id.picker_background_line).setVisibility(View.VISIBLE);
        }
        catch (Exception e)
        {
            Log.i(TAG, "setup_background_row:EE:" + e.getMessage());
        }
    }

    /** Part of onCreate(): the search button in the app bar filters the list by name. */
    private void setup_search()
    {
        try
        {
            all_entries.clear();
            all_entries.addAll(friends_list);

            final EditText field = (EditText) findViewById(R.id.picker_search_field);
            // the same text size as the message input box
            TextSizes.apply_search_text_size(field);
            field.addTextChangedListener(new TextWatcher()
            {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after)
                {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count)
                {
                }

                @Override
                public void afterTextChanged(Editable s)
                {
                    filter_list(s.toString());
                }
            });

            findViewById(R.id.picker_search_button).setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    open_search();
                }
            });
            findViewById(R.id.picker_search_close).setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    close_search();
                }
            });

            findViewById(R.id.picker_search_button).setVisibility(View.VISIBLE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void open_search()
    {
        try
        {
            search_open = true;
            final EditText field = (EditText) findViewById(R.id.picker_search_field);
            findViewById(R.id.picker_title).setVisibility(View.GONE);
            findViewById(R.id.picker_search_button).setVisibility(View.GONE);
            field.setVisibility(View.VISIBLE);
            findViewById(R.id.picker_search_close).setVisibility(View.VISIBLE);
            field.requestFocus();
            final InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null)
            {
                imm.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void close_search()
    {
        try
        {
            search_open = false;
            final EditText field = (EditText) findViewById(R.id.picker_search_field);
            final InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null)
            {
                imm.hideSoftInputFromWindow(field.getWindowToken(), 0);
            }
            field.setText("");
            field.setVisibility(View.GONE);
            findViewById(R.id.picker_search_close).setVisibility(View.GONE);
            findViewById(R.id.picker_title).setVisibility(View.VISIBLE);
            findViewById(R.id.picker_search_button).setVisibility(View.VISIBLE);
            filter_list("");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * shows only the rows whose name contains the search text (upper/lower case does not matter).
     * a section title stays only if at least one of its rows is shown.
     */
    private void filter_list(String query)
    {
        try
        {
            final String q = query.trim().toLowerCase(Locale.ROOT);
            final List<FriendSelectSingle> shown = new ArrayList<>();
            FriendSelectSingle pending_section = null;
            for (FriendSelectSingle e : all_entries)
            {
                if (e.getType() == FriendSelectSingle.TYPE_SEPARATOR)
                {
                    pending_section = e;
                    continue;
                }
                final String name = (e.getName() == null) ? "" : e.getName().toLowerCase(Locale.ROOT);
                if ((q.length() == 0) || name.contains(q))
                {
                    if (pending_section != null)
                    {
                        shown.add(pending_section);
                        pending_section = null;
                    }
                    shown.add(e);
                }
            }

            // friends_list is the list the adapter shows
            friends_list.clear();
            friends_list.addAll(shown);
            if (adapter != null)
            {
                adapter.notifyDataSetChanged();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    public void onBackPressed()
    {
        // back closes the search first, a second back leaves the picker
        if (search_open)
        {
            close_search();
            return;
        }
        super.onBackPressed();
    }

    /** a tap on a row only picks it. the confirm bar below asks before anything is sent. */
    private void pick_entry(FriendSelectSingle entry)
    {
        try
        {
            if (entry == null)
            {
                return;
            }
            picked_entry = entry;
            if (adapter != null)
            {
                adapter.set_selected(entry);
            }
            update_confirm_bar();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of pick_entry(): fills and shows the confirm bar for the picked row. */
    private void update_confirm_bar()
    {
        try
        {
            final View bar = findViewById(R.id.picker_confirm_bar);
            if (picked_entry == null)
            {
                bar.setVisibility(View.GONE);
                return;
            }

            final TextView text = (TextView) findViewById(R.id.picker_confirm_text);
            final TextView button_text = (TextView) findViewById(R.id.picker_confirm_button_text);
            final String name = picked_entry.getName();

            if (invite_mode)
            {
                button_text.setText(R.string.picker_btn_invite);
                if (invite_target_name != null)
                {
                    text.setText(getString(R.string.picker_bar_invite_to, name, invite_target_name));
                }
                else
                {
                    text.setText(getString(R.string.picker_bar_invite, name));
                }
            }
            else
            {
                button_text.setText(R.string.picker_btn_send);
                text.setText(share_confirm_text(name));
            }

            findViewById(R.id.picker_confirm_button).setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    return_selected_entry(picked_entry);
                }
            });

            bar.setVisibility(View.VISIBLE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** "Send 1 photo to Alice", "Send 3 files to Alice", "Send the text to Alice" */
    private String share_confirm_text(String name)
    {
        try
        {
            if (share_kind == SharePreview.KIND_TEXT)
            {
                return getString(R.string.picker_bar_send_text, name);
            }
            if (share_kind == SharePreview.KIND_PHOTOS)
            {
                return getResources().getQuantityString(R.plurals.picker_bar_send_photos, share_count, share_count, name);
            }
            if (share_kind == SharePreview.KIND_FILES)
            {
                return getResources().getQuantityString(R.plurals.picker_bar_send_files, share_count, share_count, name);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        // nothing known about the share: the button alone says enough
        return "";
    }

    private void return_selected_entry(FriendSelectSingle entry)
    {
        if (entry == null)
        {
            return;
        }

        final Intent data = new Intent();
        if (entry.getType() == FriendSelectSingle.TYPE_FRIEND)
        {
            data.setData(Uri.parse("0:" + entry.pubkey));
        }
        else if (entry.getType() == FriendSelectSingle.TYPE_NGC_GROUP)
        {
            data.setData(Uri.parse("2:" + entry.pubkey));
        }
        else
        {
            return;
        }

        setResult(RESULT_OK, data);
        finish();
    }

    private String build_empty_message(@Nullable List<FriendList> fl, @Nullable List<GroupDB> gr,
                                       int also_offline_friends, int also_ngc_groups)
    {
        final int friend_count = (fl != null) ? fl.size() : 0;
        final int group_count = (gr != null) ? gr.size() : 0;

        final boolean wants_groups = (also_ngc_groups == 1);
        final boolean online_only = (also_offline_friends != 1);

        if (wants_groups)
        {
            if ((friend_count == 0) && (group_count == 0))
            {
                if (online_only)
                {
                    return getString(R.string.friend_select_nothing) + "\n\n" + getString(R.string.select_empty_a);
                }
                return getString(R.string.friend_select_nothing) + "\n\n" + getString(R.string.select_empty_b);
            }

            if (friend_count == 0)
            {
                if (online_only)
                {
                    return getString(R.string.friend_select_nothing) + "\n\n" + getString(R.string.select_empty_c);
                }
                return getString(R.string.friend_select_nothing) + "\n\n" + getString(R.string.select_empty_d);
            }

            if (group_count == 0)
            {
                return getString(R.string.friend_select_nothing) + "\n\n" + getString(R.string.select_empty_c);
            }

            return getString(R.string.friend_select_nothing) + "\n\n" + getString(R.string.select_empty_e);
        }

        // friends only
        if (!(friend_count == 0))
        {
            return getString(R.string.friend_select_nothing) + "\n\n" + getString(R.string.select_empty_f);
        }
        if (!online_only)
        {
            return getString(R.string.friend_select_nothing) + "\n\n" + getString(R.string.select_empty_g);
        }
        return getString(R.string.friend_select_nothing) + "\n\n" + getString(R.string.select_empty_f) + "\n\n" +
               getString(R.string.select_empty_h);










    }

    private static String bubble_char(String name)
    {
        try
        {
            if ((name != null) && (name.trim().length() > 0))
            {
                return name.trim().substring(0, 1).toUpperCase(Locale.ENGLISH);
            }
        }
        catch (Exception ignored)
        {
        }
        return "#";
    }

    private static int selection_bucket(FriendSelectSingle e)
    {
        if (e.pinned)
        {
            return BUCKET_PINNED;
        }
        if (e.online)
        {
            return BUCKET_ONLINE;
        }
        return BUCKET_REST;










    }

    private static boolean is_group_connected_for_selection(GroupDB g)
    {
        try
        {
            if ((g == null) || (!g.group_active) || (g.group_we_left))
            {
                return false;
            }

            return (tox_group_is_connected(tox_group_by_groupid__wrapper(g.group_identifier)) ==
                    TRIFAGlobals.TOX_GROUP_CONNECTION_STATUS.TOX_GROUP_CONNECTION_STATUS_CONNECTED.value);
        }
        catch (Exception e)
        {
            return false;
        }
    }
}
