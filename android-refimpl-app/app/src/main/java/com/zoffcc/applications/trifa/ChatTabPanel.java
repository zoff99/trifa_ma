package com.zoffcc.applications.trifa;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.l4digital.fastscroll.FastScroller;
import com.zoffcc.applications.sorm.Message;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperFriend.get_friend_name_from_pubkey;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_get_public_key__wrapper;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_CONTROL.TOX_FILE_CONTROL_CANCEL;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_FILE;

/**
 * The Media, Files and Voice tab views of a friend chat.
 *
 * The panel lies on top of the message list. It loads the finished files
 * of the chat in a background thread, shows a skeleton while loading, and
 * shows an empty state when there is nothing to show.
 *
 * Media = grid with a summary card, Files = list rows, Voice = list rows.
 * Tapping an entry jumps to that message (images open the viewer).
 */
public class ChatTabPanel
{
    /** Item types of the list. */
    private static final int ITEM_SUMMARY = 0;
    private static final int ITEM_SECTION = 1;
    private static final int ITEM_THUMB = 2;
    private static final int ITEM_FILE = 3;
    private static final int ITEM_VOICE = 4;
    private static final int ITEM_SORT = 5;

    /**
     * The list is shown first with quick data only (name, type, date).
     * The slower details (real size, real name, storage) are gathered this
     * much later, so the images show up before the database gets busy, in ms.
     */
    private static final int DETAILS_DELAY_MS = 1500;
    /** Size of the array of count_finished_files_per_tab(): one slot per tab (All, Media, Files, Voice). */
    private static final int TAB_COUNT_SLOTS = 4;

    /** Stable id of the summary row and of the sort row (messages use their database id). */
    private static final long ROW_ID_SUMMARY = -1L;
    private static final long ROW_ID_SORT = -2L;
    /** Section rows (month titles) get ids below this one. */
    private static final long ROW_ID_SECTION_BASE = -1000L;

    /** Sort order of the Files and Voice lists. The tap on the sort button goes to the next one. */
    private static final int SORT_NEWEST = 0;
    private static final int SORT_LARGEST = 1;
    private static final int SORT_SMALLEST = 2;
    private static final int SORT_MODES = 3;

    /** Sort order the user picked, kept while the app runs. */
    private static int sort_mode = SORT_NEWEST;

    /** Number of columns of the media grid. */
    private static final int MEDIA_COLUMNS = 3;

    /** Number of grey rows in the loading skeleton. */
    private static final int SKELETON_ROWS = 7;
    private static final int SKELETON_THUMBS = 9;

    /** Size of a grid thumbnail in dp (only used as a load limit). */
    private static final int THUMB_LOAD_DP = 150;

    /**
     * Wait this long before making a video thumbnail, so tiles that fly by
     * while scrolling are skipped, in ms.
     */
    private static final int VIDEO_THUMB_DELAY_MS = 250;

    /** Summary bar: corner radius and gap between the colored parts, in dp. */
    private static final int SUMMARY_BAR_RADIUS_DP = 4;
    private static final int SUMMARY_BAR_GAP_DP = 2;

    /** Legend of the summary card: color square size, its corner radius, gaps and text sizes. */
    private static final int LEGEND_SQUARE_DP = 12;
    private static final int LEGEND_SQUARE_RADIUS_DP = 3;
    private static final int LEGEND_ROW_GAP_DP = 8;
    private static final int LEGEND_NAME_GAP_DP = 10;
    private static final int LEGEND_BYTES_GAP_DP = 12;
    private static final float LEGEND_TEXT_SP = 14f;
    private static final float LEGEND_COUNT_TEXT_SP = 12f;
    /** The arrow of the summary card points up while the legend is open. */
    private static final float LEGEND_ARROW_OPEN_ROTATION = 180f;

    /** Corner radius of a grid tile in dp. */
    private static final int THUMB_RADIUS_DP = 6;

    /** Skeleton line widths in dp, repeated for every row. */
    private static final int[] SKELETON_LINE1_DP = {180, 150, 200, 130, 170, 190, 140};
    private static final int[] SKELETON_LINE2_DP = {110, 90, 120, 100, 80, 115, 95};

    /** Called when the user taps an entry. */
    public interface Listener
    {
        void on_jump_to_message(long message_id);
    }

    /** One entry of the list. */
    private static class Item
    {
        int type;
        Message message;
        String title = "";
        String meta = "";
        String who = "";
        String mime = null;
        /** Group chat only: the GroupMessage this entry stands for (item.message is a copy of it). */
        com.zoffcc.applications.sorm.GroupMessage group_message = null;
        /** Where the file is: ChatVoiceWaveformExtractor.SOURCE_VFS, _SAF or _FILE. */
        int source = ChatVoiceWaveformExtractor.SOURCE_VFS;
        String date = "";
        long timestamp = 0;
        /** Summary card only: false while the sizes are still being gathered. */
        boolean details_known = false;
        int kind = ChatUI.FT_KIND_OTHER;
        String filename = "";
        long size_total = 0;
        String summary_text = "";
        /** Summary bar: bytes per tile color, in the order they appear. */
        java.util.LinkedHashMap<Integer, Long> segments = new java.util.LinkedHashMap<>();
        /** Summary card only: one legend line per color, biggest first. */
        List<LegendEntry> legend = new ArrayList<>();
        int count = 0;
    }

    /** One line of the legend: a color, its name, how many files and how many bytes. */
    private static class LegendEntry
    {
        int color;
        int label;
        int files = 0;
        long bytes = 0;
    }

    /**
     * Video tiles that are on screen and wait for their thumbnail. The
     * thumbnailer asks this from its thread, so it is a thread safe set.
     */
    private final java.util.Set<String> wanted_video_paths =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<String, Boolean>());

    /**
     * The panel of the chat screen that was opened last. The image and
     * video viewer uses it for "Show in chat". Weak, so a closed
     * chat screen is not kept in memory.
     */
    private static java.lang.ref.WeakReference<ChatTabPanel> open_panel = new java.lang.ref.WeakReference<>(null);

    /** No "Show in chat" jump is waiting. */
    private static final long NO_PENDING_JUMP = -1L;
    /** Message id of a "Show in chat" jump that waits for the chat screen to come back. */
    private long pending_jump_message_id = NO_PENDING_JUMP;

    /** True while the legend of the summary card is open (a tap on the card opens or closes it). */
    private boolean legend_open = false;

    private final Activity activity;
    private final Listener listener;
    private final View panel;
    private final RecyclerView list_view;
    private final LinearLayout skeleton;
    private final View empty_view;
    private final View empty_box;
    private final ImageView empty_icon;
    private final TextView empty_title;
    private final TextView empty_text;
    private final View progress;
    private final PanelAdapter adapter = new PanelAdapter();
    /** Files tab search: the bar, the text field, the "2 / 23" count and the clear button. */
    private final View search_bar;
    private final android.widget.EditText search_input;
    private final TextView search_count;
    private final View search_clear;
    /** What the user typed in the Files tab search, "" = show all files. */
    private String search_query = "";
    private int load_generation = 0;
    private int shown_tab = MessageListFragment.TAB_ALL;

    /** Group chat: the group id. null = friend chat. */
    private String group_id = null;

    /** Makes this panel show the files of a group chat instead of a friend chat. */
    void set_group(String new_group_id)
    {
        group_id = new_group_id;
    }

    // ------------------------------------------------------------------
    // group chat support: group files are turned into Message copies, so
    // the lists, sizes and "open" code work the same for both chats
    // ------------------------------------------------------------------

    /** File messages of a group, oldest first. */
    static List<com.zoffcc.applications.sorm.GroupMessage> query_group_files(String group_id)
    {
        final List<com.zoffcc.applications.sorm.GroupMessage> result = new ArrayList<>();
        try
        {
            final List<com.zoffcc.applications.sorm.GroupMessage> all = DBHelperGroupMessage.__db__list_group_messages_by_group_id_and_msg_type_sorted(group_id, TRIFA_MSG_FILE.value);
            for (com.zoffcc.applications.sorm.GroupMessage gm : all)
            {
                if ((gm.filename_fullpath != null) && (gm.filename_fullpath.length() > 0))
                {
                    result.add(gm);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return result;
    }

    /** A Message copy of a group file message (only the fields the panel uses). */
    static Message message_from_group(com.zoffcc.applications.sorm.GroupMessage gm)
    {
        final Message m = new Message();
        m.id = gm.id;
        m.direction = gm.direction;
        m.TRIFA_MESSAGE_TYPE = gm.TRIFA_MESSAGE_TYPE;
        m.filename_fullpath = gm.filename_fullpath;
        m.storage_frame_work = gm.storage_frame_work;
        m.filetransfer_id = -1;
        m.filedb_id = -1;
        m.tox_friendpubkey = gm.tox_group_peer_pubkey;
        m.sent_timestamp = gm.sent_timestamp;
        m.rcvd_timestamp = gm.rcvd_timestamp;
        m.msg_version = 1;
        return m;
    }

    /** True while messages are selected in this chat (friend or group). */
    private boolean select_mode_active()
    {
        if (group_id != null)
        {
            return (GroupMessageListActivity.amode != null) || (!MainActivity.selected_group_messages.isEmpty());
        }
        return ChatSelectDecoration.select_mode_active();
    }

    private boolean is_selected(Item item)
    {
        if (group_id != null)
        {
            return MainActivity.selected_group_messages.contains(item.message.id);
        }
        return MainActivity.selected_messages.contains(item.message.id);
    }

    /** Tap while selecting: select or unselect the entry. */
    private void toggle_selection(Item item)
    {
        final boolean selected = is_selected(item);
        if (group_id != null)
        {
            GroupMessageListActivity.onClick_message_helper(null, selected, item.group_message);
            refresh_selection();
            return;
        }
        MessageListActivity.onClick_message_helper(null, selected, item.message);
    }

    /** Long press: start selecting with this entry. */
    private void start_selection(Item item)
    {
        if (group_id != null)
        {
            GroupMessageListActivity.onLongClick_message_helper(activity, null, false, item.group_message);
            refresh_selection();
            return;
        }
        MessageListActivity.onLongClick_message_helper(activity, null, false, item.message);
    }

    ChatTabPanel(Activity activity, Listener listener)
    {
        this.activity = activity;
        this.listener = listener;
        panel = activity.findViewById(R.id.chat_tab_panel);
        list_view = activity.findViewById(R.id.chat_tab_list);
        skeleton = activity.findViewById(R.id.chat_tab_skeleton);
        empty_view = activity.findViewById(R.id.chat_tab_empty);
        empty_box = activity.findViewById(R.id.chat_tab_empty_box);
        empty_icon = activity.findViewById(R.id.chat_tab_empty_icon);
        empty_title = activity.findViewById(R.id.chat_tab_empty_title);
        empty_text = activity.findViewById(R.id.chat_tab_empty_text);
        progress = activity.findViewById(R.id.chat_tab_progress);
        search_bar = activity.findViewById(R.id.chat_tab_search_bar);
        search_input = activity.findViewById(R.id.chat_tab_search_input);
        // the same text size as the message input box
        TextSizes.apply_search_text_size(search_input);
        search_count = activity.findViewById(R.id.chat_tab_search_count);
        search_clear = activity.findViewById(R.id.chat_tab_search_clear);
        bind_search();
        // stable ids: a list update keeps each row on its own view, so a
        // voice message that plays is not stopped by a redraw
        adapter.setHasStableIds(true);
        list_view.setAdapter(adapter);
        open_panel = new java.lang.ref.WeakReference<>(this);
    }

    /** "Show in chat": switches to the All tab and scrolls to this message. */
    void show_message_in_chat(long message_id)
    {
        try
        {
            listener.on_jump_to_message(message_id);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * "Show in chat" from the image and video viewer: the chat
     * screen it was opened from shows the message (message id of a
     * friend message or of a group message, like the list uses).
     * <p>
     * The chat screen is paused while the viewer is open (its friend or
     * group and its message list are not set then), so the jump only waits
     * here and run_pending_jump() does it when the chat screen is back.
     */
    static void show_in_open_chat(final long message_id)
    {
        try
        {
            final ChatTabPanel panel = open_panel.get();
            if ((panel == null) || (message_id < 0) || panel.activity.isFinishing())
            {
                return;
            }
            panel.pending_jump_message_id = message_id;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Called at the end of onResume() of the chat screen: does a waiting
     * "Show in chat" jump. Posted, so it runs after the message list has
     * finished its own onResume() (that one may load the list again).
     */
    void run_pending_jump()
    {
        try
        {
            final long message_id = pending_jump_message_id;
            if (message_id < 0)
            {
                return;
            }
            pending_jump_message_id = NO_PENDING_JUMP;
            panel.post(new Runnable()
            {
                @Override
                public void run()
                {
                    show_message_in_chat(message_id);
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // finished files of a chat (also used for the tab counts)
    // ------------------------------------------------------------------

    /** Finished file messages of a friend, oldest first. */
    static List<Message> query_finished_files(String friend_pubkey)
    {
        final List<Message> result = new ArrayList<>();
        try
        {
            final List<Message> all = DBHelperMessage.__db__list_messages_by_friend_pubkey_and_msg_type_sorted(friend_pubkey, TRIFA_MSG_FILE.value);
            for (Message m : all)
            {
                if ((m.state == TOX_FILE_CONTROL_CANCEL.value) && (m.filedb_id != -1))
                {
                    result.add(m);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return result;
    }

    /**
     * Counts the finished files of a friend per tab. Returns an array that
     * is indexed with MessageListFragment.TAB_MEDIA, TAB_FILES and TAB_VOICE.
     * <p>
     * This is the cheap version for the numbers on the tabs: one database
     * query that filters and does not sort, and the tab of a file comes
     * from its path alone (the same rule the tab lists use in build_items),
     * so there is no other database or storage access per file.
     */
    static int[] count_finished_files_per_tab(String friend_pubkey)
    {
        final int[] counts = new int[TAB_COUNT_SLOTS];
        try
        {
            final List<Message> files = DBHelperMessage.__db__list_messages_by_friend_type_state_filedb_not(friend_pubkey, TRIFA_MSG_FILE.value, TOX_FILE_CONTROL_CANCEL.value, -1);
            for (Message m : files)
            {
                final String filename = quick_filename(m.filename_fullpath);
                String mime = null;
                try
                {
                    mime = java.net.URLConnection.guessContentTypeFromName(filename.toLowerCase(Locale.US));
                }
                catch (Exception ignored)
                {
                }
                counts[tab_of_kind(ChatUI.ftKind(mime, filename))]++;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return counts;
    }

    // ------------------------------------------------------------------
    // show and hide
    // ------------------------------------------------------------------

    /** Shows the panel for one tab (Media, Files or Voice) and loads it. */
    void show_tab(final int tab, final long friendnum)
    {
        stop_voice_players();
        clear_search();
        shown_tab = tab;
        load_generation++;
        final int generation = load_generation;
        panel.setBackgroundColor(ChatUI.color(activity, R.color.chat_composer));
        panel.setVisibility(View.VISIBLE);
        set_empty_card_style(false);
        show_loading(tab);

        final Context app_context = activity.getApplicationContext();
        new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    final List<Item> items = build_items(app_context, tab, friendnum, group_id);
                    activity.runOnUiThread(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            // a newer tab was opened meanwhile: drop this result
                            if (generation != load_generation)
                            {
                                return;
                            }
                            show_items(tab, items);
                            schedule_details(generation, tab, items);
                        }
                    });
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        }, "chat_tab_panel_load").start();
    }

    /** Hides the panel again (back to the message list). */
    void hide()
    {
        stop_voice_players();
        free_video_thumbnails();
        clear_search();
        load_generation++;
        panel.setVisibility(View.GONE);
        empty_view.setVisibility(View.GONE);
    }

    /** True while the chat screen opened last shows one of the file tabs. */
    static boolean open_panel_is_showing_tab()
    {
        try
        {
            final ChatTabPanel panel = open_panel.get();
            return (panel != null) && (!panel.activity.isFinishing()) && panel.is_showing_tab();
        }
        catch (Exception e)
        {
            return false;
        }
    }

    boolean is_showing_tab()
    {
        return (panel.getVisibility() == View.VISIBLE) && (shown_tab != MessageListFragment.TAB_ALL);
    }

    /**
     * Shows a centered message over the wallpaper (empty chat card or the
     * "no search result" state). The message list stays visible behind it.
     */
    void show_message_over_list(int icon, String title, String text, boolean as_card)
    {
        load_generation++;
        clear_search();
        shown_tab = MessageListFragment.TAB_ALL;
        panel.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        panel.setVisibility(View.VISIBLE);
        list_view.setVisibility(View.GONE);
        skeleton.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        set_empty_card_style(as_card);
        empty_icon.setImageResource(icon);
        empty_title.setText(title);
        empty_text.setText(text);
        empty_view.setVisibility(View.VISIBLE);
    }

    private void set_empty_card_style(boolean as_card)
    {
        final int pad = ChatUI.dp(activity, as_card ? 24 : 0);
        empty_box.setBackgroundResource(as_card ? R.drawable.chat_empty_card_bg : 0);
        empty_box.setPadding(pad, pad + pad / 6, pad, pad + pad / 6);
    }

    // ------------------------------------------------------------------
    // Files tab search
    // ------------------------------------------------------------------

    /** Typing filters the Files tab, the clear button empties the field. */
    private void bind_search()
    {
        search_input.addTextChangedListener(new android.text.TextWatcher()
        {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after)
            {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count)
            {
            }

            @Override
            public void afterTextChanged(android.text.Editable text)
            {
                try
                {
                    search_query = text.toString().trim().toLowerCase(Locale.ROOT);
                    search_clear.setVisibility((text.length() > 0) ? View.VISIBLE : View.GONE);
                    adapter.refilter();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
        search_input.setOnEditorActionListener(new TextView.OnEditorActionListener()
        {
            @Override
            public boolean onEditorAction(TextView view, int action_id, android.view.KeyEvent event)
            {
                // "search" on the keyboard: the list is already filtered, just close the keyboard
                hide_keyboard();
                return true;
            }
        });
        search_clear.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View view)
            {
                search_input.setText("");
            }
        });
    }

    /** Empties the search and hides its bar (other tab, or panel closed). */
    private void clear_search()
    {
        try
        {
            hide_keyboard();
            search_query = "";
            if (search_input.length() > 0)
            {
                search_input.setText("");
            }
            search_count.setVisibility(View.GONE);
            search_bar.setVisibility(View.GONE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Closes the keyboard, but only when it is open for the search field of
     * this panel. hide() runs every time the message list was filled, also
     * while the user types into the message search at the top: that keyboard
     * must stay open.
     */
    private void hide_keyboard()
    {
        try
        {
            if (!search_input.hasFocus())
            {
                // the keyboard (if any) belongs to another field: leave it alone
                return;
            }
            final android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null)
            {
                imm.hideSoftInputFromWindow(search_input.getWindowToken(), 0);
            }
            search_input.clearFocus();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Files tab with search text: keeps the summary and sort rows and the
     * files whose name contains the text (upper or lower case does not
     * matter). Everything else is returned as it is. Also updates the
     * "2 / 23" count next to the search field.
     */
    private List<Item> filter_items(List<Item> all)
    {
        if ((shown_tab != MessageListFragment.TAB_FILES) || search_query.isEmpty())
        {
            search_count.setVisibility(View.GONE);
            return all;
        }
        final List<Item> result = new ArrayList<>();
        int files_all = 0;
        int files_found = 0;
        for (Item item : all)
        {
            if (item.type != ITEM_FILE)
            {
                // summary and sort rows stay, the summary shows all files
                result.add(item);
                continue;
            }
            files_all++;
            String name = item.filename;
            if ((name == null) || name.isEmpty())
            {
                name = item.title;
            }
            if ((name != null) && name.toLowerCase(Locale.ROOT).contains(search_query))
            {
                result.add(item);
                files_found++;
            }
        }
        // plain numbers, the same in every language
        search_count.setText(files_found + " / " + files_all);
        search_count.setVisibility(View.VISIBLE);
        return result;
    }

    // ------------------------------------------------------------------
    // loading and empty states
    // ------------------------------------------------------------------

    private void show_loading(int tab)
    {
        search_bar.setVisibility(View.GONE);
        list_view.setVisibility(View.GONE);
        empty_view.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        skeleton.removeAllViews();
        final LayoutInflater inflater = LayoutInflater.from(activity);
        if (tab == MessageListFragment.TAB_MEDIA)
        {
            skeleton.addView(inflater.inflate(R.layout.chat_tab_item_summary, skeleton, false));
            for (int row = 0; row < SKELETON_THUMBS / MEDIA_COLUMNS; row++)
            {
                final LinearLayout line = new LinearLayout(activity);
                line.setOrientation(LinearLayout.HORIZONTAL);
                for (int col = 0; col < MEDIA_COLUMNS; col++)
                {
                    final View cell = inflater.inflate(R.layout.chat_tab_item_thumb, line, false);
                    cell.findViewById(R.id.chat_tab_thumb_kind).setVisibility(View.GONE);
                    cell.findViewById(R.id.chat_tab_thumb_play).setVisibility(View.GONE);
                    line.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
                skeleton.addView(line);
            }
        }
        else
        {
            for (int i = 0; i < SKELETON_ROWS; i++)
            {
                final View row = inflater.inflate(R.layout.chat_tab_skeleton_row, skeleton, false);
                row.findViewById(R.id.chat_tab_skeleton_line1).getLayoutParams().width =
                        ChatUI.dp(activity, SKELETON_LINE1_DP[i % SKELETON_LINE1_DP.length]);
                row.findViewById(R.id.chat_tab_skeleton_line2).getLayoutParams().width =
                        ChatUI.dp(activity, SKELETON_LINE2_DP[i % SKELETON_LINE2_DP.length]);
                skeleton.addView(row);
            }
        }
        skeleton.setVisibility(View.VISIBLE);
    }

    private void show_items(int tab, List<Item> items)
    {
        try
        {
            progress.setVisibility(View.GONE);
            skeleton.setVisibility(View.GONE);
            // the search bar is only there when the Files tab has files
            search_bar.setVisibility(((tab == MessageListFragment.TAB_FILES) && (!items.isEmpty())) ? View.VISIBLE : View.GONE);
            if (items.isEmpty())
            {
                list_view.setVisibility(View.GONE);
                final int icon;
                final int title;
                final int text;
                if (tab == MessageListFragment.TAB_MEDIA)
                {
                    icon = R.drawable.chat_ic_empty_media;
                    title = R.string.chat_tab_empty_media_title;
                    text = R.string.chat_tab_empty_media_text;
                }
                else if (tab == MessageListFragment.TAB_FILES)
                {
                    icon = R.drawable.chat_ic_empty_files;
                    title = R.string.chat_tab_empty_files_title;
                    text = R.string.chat_tab_empty_files_text;
                }
                else
                {
                    icon = R.drawable.chat_ic_empty_voice;
                    title = R.string.chat_tab_empty_voice_title;
                    text = R.string.chat_tab_empty_voice_text;
                }
                empty_icon.setImageResource(icon);
                empty_title.setText(title);
                empty_text.setText(text);
                empty_view.setVisibility(View.VISIBLE);
                return;
            }
            empty_view.setVisibility(View.GONE);
            if (tab == MessageListFragment.TAB_MEDIA)
            {
                final GridLayoutManager grid = new GridLayoutManager(activity, MEDIA_COLUMNS);
                grid.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup()
                {
                    @Override
                    public int getSpanSize(int position)
                    {
                        return (adapter.getItemViewType(position) == ITEM_THUMB) ? 1 : MEDIA_COLUMNS;
                    }
                });
                list_view.setLayoutManager(grid);
            }
            else
            {
                list_view.setLayoutManager(new LinearLayoutManager(activity));
            }
            adapter.set_items(items);
            list_view.setVisibility(View.VISIBLE);
            list_view.scrollToPosition(0);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // building the entries (runs in the background thread)
    // ------------------------------------------------------------------

    /**
     * Quick file name from the path alone, no database or storage access.
     * For a content:// uri this is the last part of the decoded uri; the
     * real name is set later by load_details().
     */
    private static String quick_filename(String path)
    {
        try
        {
            if (path == null)
            {
                return "";
            }
            String clean = path;
            if (clean.startsWith("content://"))
            {
                clean = android.net.Uri.decode(clean);
            }
            final int slash = clean.lastIndexOf('/');
            if ((slash >= 0) && (slash < clean.length() - 1))
            {
                return clean.substring(slash + 1);
            }
            return clean;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return "";
    }

    /** Tab of a file kind: images and videos are media, audio is voice, the rest are files. */
    private static int tab_of_kind(int kind)
    {
        if (kind == ChatUI.FT_KIND_AUDIO)
        {
            return MessageListFragment.TAB_VOICE;
        }
        if ((kind == ChatUI.FT_KIND_IMAGE) || (kind == ChatUI.FT_KIND_VIDEO))
        {
            return MessageListFragment.TAB_MEDIA;
        }
        return MessageListFragment.TAB_FILES;
    }

    /**
     * Phase 1: builds the list from quick data only (one database query).
     * Sizes are 0 and the summary shows no total yet; load_details() fills
     * them in a bit later.
     */
    private static List<Item> build_items(Context context, int tab, long friendnum, String group_id)
    {
        final List<Item> items = new ArrayList<>();
        // group chat: the group file messages as Message copies, plus who sent them
        final List<Message> files = new ArrayList<>();
        final java.util.Map<Long, com.zoffcc.applications.sorm.GroupMessage> group_messages = new java.util.HashMap<>();
        if (group_id != null)
        {
            for (com.zoffcc.applications.sorm.GroupMessage gm : query_group_files(group_id))
            {
                files.add(message_from_group(gm));
                group_messages.put(gm.id, gm);
            }
        }
        else
        {
            files.addAll(query_finished_files(tox_friend_get_public_key__wrapper(friendnum)));
        }
        // newest first
        Collections.reverse(files);

        // all messages of this chat are from the same friend: look the name up once
        String friend_name = null;
        final String you = context.getString(R.string.chat_you);

        final List<Item> rows = new ArrayList<>();
        for (Message m : files)
        {
            final String filename = quick_filename(m.filename_fullpath);
            String mime = null;
            try
            {
                mime = java.net.URLConnection.guessContentTypeFromName(filename.toLowerCase(Locale.US));
            }
            catch (Exception ignored)
            {
            }
            final int kind = ChatUI.ftKind(mime, filename);
            if (tab_of_kind(kind) != tab)
            {
                continue;
            }
            final com.zoffcc.applications.sorm.GroupMessage group_message = group_messages.get(m.id);
            if ((group_message == null) && (m.direction == 0) && (friend_name == null))
            {
                friend_name = get_friend_name_from_pubkey(m.tox_friendpubkey);
            }
            add_file_row(context, tab, friend_name, you, rows, m, filename, mime, kind, group_message);
        }

        if (rows.isEmpty())
        {
            return rows;
        }

        add_summary_card(context, tab, items, rows);

        if (tab != MessageListFragment.TAB_MEDIA)
        {
            final Item sort_row = new Item();
            sort_row.type = ITEM_SORT;
            items.add(sort_row);
            sort_rows(rows);
            items.addAll(rows);
            return items;
        }

        // media: one grid section per month

        add_month_sections(items, rows);
        return items;
    }

    /** Part of build_items(): adds one file row with sender, date and size. */
    private static void add_file_row(final Context context, final int tab, final String friend_name, final String you, final List<Item> rows, final Message m, final String filename, final String mime, final int kind, final com.zoffcc.applications.sorm.GroupMessage group_message)
    {
        try
        {
            String who = (m.direction != 0) ? you : friend_name;
            if ((group_message != null) && (m.direction == 0))
            {
                // group: sender name and short key (names can be the same)
                who = ((group_message.tox_group_peername != null) ? group_message.tox_group_peername : "") +
                      " \u00B7 " + ChatUI.shortPeerId(group_message.tox_group_peer_pubkey);
            }
            final long timestamp = tab_timestamp(m);

            final Item item = new Item();
            item.message = m;
            item.group_message = group_message;
            item.filename = filename;
            item.mime = mime;
            // quick guess of the storage: received files are encrypted,
            // content:// is the storage framework, the rest are normal files
            if ((m.filename_fullpath != null) && m.filename_fullpath.startsWith("content://"))
            {
                item.source = ChatVoiceWaveformExtractor.SOURCE_SAF;
            }
            else if (m.direction == 0)
            {
                item.source = ChatVoiceWaveformExtractor.SOURCE_VFS;
            }
            else
            {
                item.source = ChatVoiceWaveformExtractor.SOURCE_FILE;
            }
            item.kind = kind;
            item.title = filename;
            item.size_total = 0;
            item.date = short_date(context, timestamp);
            item.who = who;
            item.meta = who;
            item.type = (tab == MessageListFragment.TAB_MEDIA) ? ITEM_THUMB :
                        (tab == MessageListFragment.TAB_VOICE) ? ITEM_VOICE : ITEM_FILE;
            // the month is kept in "count" for the grid sections
            item.count = (int) (timestamp / 1000L);
            item.timestamp = timestamp;
            rows.add(item);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of build_items(): adds the summary card with the colored size bar. */
    private static void add_summary_card(final Context context, final int tab, final List<Item> items, final List<Item> rows)
    {
        try
        {
            // every tab starts with a summary card: total size, count, and a
            // bar with one colored part per file kind
            final Item summary = new Item();
            summary.type = ITEM_SUMMARY;
            // the total and the colored bar come later, from load_details()
            summary.count = rows.size();
            final int summary_label;
            if (tab == MessageListFragment.TAB_MEDIA)
            {
                summary_label = R.string.chat_tab_media_summary;
            }
            else if (tab == MessageListFragment.TAB_FILES)
            {
                summary_label = R.string.chat_tab_files_summary;
            }
            else
            {
                summary_label = R.string.chat_tab_voice_summary;
            }
            summary.summary_text = context.getString(summary_label, summary.count);
            items.add(summary);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of build_items(): adds a header row for each month. */
    private static void add_month_sections(final List<Item> items, final List<Item> rows)
    {
        try
        {
            final SimpleDateFormat month_format = new SimpleDateFormat("MMMM yyyy", Locale.getDefault());
            String last_month = null;
            for (Item row : rows)
            {
                final String month = month_format.format(new Date(row.count * 1000L));
                if (!month.equals(last_month))
                {
                    final Item section = new Item();
                    section.type = ITEM_SECTION;
                    section.title = month;
                    items.add(section);
                    last_month = month;
                }
                items.add(row);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Slow details of one row, gathered by load_details(). */
    private static class Details
    {
        String filename;
        String mime;
        int source;
        long size;
    }

    /**
     * Phase 2 (background thread): real name, type, storage and size of
     * every row. This asks the database and the storage for each file.
     */
    private static List<Details> load_details(Context context, List<Item> items)
    {
        final List<Details> result = new ArrayList<>();
        for (Item item : items)
        {
            if (item.message == null)
            {
                result.add(null);
                continue;
            }
            final Details d = new Details();
            final Message m = item.message;
            try
            {
                d.filename = ChatFtOutgoingCard.filename_of(context, m.filename_fullpath, m.storage_frame_work,
                                                            m.filetransfer_id);
                d.mime = ChatFtOutgoingCard.mime_of(context, m.filename_fullpath, m.storage_frame_work,
                                                    d.filename);
                d.source = ChatVoiceWaveformExtractor.sourceOf(m.filename_fullpath);
                d.size = ChatFtOutgoingCard.filesize_of_message(context, m);
            }
            catch (Exception e)
            {
                e.printStackTrace();
                d.filename = item.filename;
                d.mime = item.mime;
                d.source = item.source;
                d.size = 0;
            }
            result.add(d);
        }
        return result;
    }

    /**
     * Starts phase 2 a bit later (DETAILS_DELAY_MS), so the first images
     * are on screen before the database gets busy. The result is dropped
     * when another tab was opened in the meantime.
     */
    private void schedule_details(final int generation, final int tab, final List<Item> items)
    {
        final Context app_context = activity.getApplicationContext();
        list_view.postDelayed(new Runnable()
        {
            @Override
            public void run()
            {
                if (generation != load_generation)
                {
                    return;
                }
                new Thread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        try
                        {
                            final List<Details> details = load_details(app_context, items);
                            activity.runOnUiThread(new Runnable()
                            {
                                @Override
                                public void run()
                                {
                                    if (generation == load_generation)
                                    {
                                        apply_details(tab, items, details);
                                    }
                                }
                            });
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }
                    }
                }, "chat_tab_panel_details").start();
            }
        }, DETAILS_DELAY_MS);
    }

    /** Puts the details into the rows and fills the summary card (UI thread). */
    private void apply_details(int tab, List<Item> items, List<Details> details)
    {
        try
        {
            Item summary = null;
            long total = 0;
            final java.util.LinkedHashMap<Integer, Long> segments = new java.util.LinkedHashMap<>();
            final java.util.LinkedHashMap<Integer, LegendEntry> legend = new java.util.LinkedHashMap<>();
            for (int i = 0; i < items.size(); i++)
            {
                final Item item = items.get(i);
                if (item.type == ITEM_SUMMARY)
                {
                    summary = item;
                }
                final Details d = details.get(i);
                if (d == null)
                {
                    continue;
                }
                item.filename = d.filename;
                item.title = d.filename;
                item.mime = d.mime;
                item.source = d.source;
                item.size_total = d.size;
                item.meta = ChatUI.ftSize(d.size) + " \u00B7 " + item.who;
                total += d.size;
                final int color = ChatUI.ftTypeColor(d.mime, d.filename);
                final Long before = segments.get(color);
                segments.put(color, ((before != null) ? before : 0L) + d.size);
                // legend: count the files and bytes of each color
                LegendEntry entry = legend.get(color);
                if (entry == null)
                {
                    entry = new LegendEntry();
                    entry.color = color;
                    entry.label = ChatUI.ftKindNameRes(d.mime, d.filename);
                    legend.put(color, entry);
                }
                entry.files = entry.files + 1;
                entry.bytes = entry.bytes + d.size;
            }
            if (summary != null)
            {
                summary.size_total = total;
                summary.segments = segments;
                summary.legend = sorted_legend(legend);
                summary.details_known = true;
            }
            if (tab != MessageListFragment.TAB_MEDIA)
            {
                // Files and Voice: the list is built again in every sort order
                // (newest first too), so the sizes show up in all of them
                adapter.set_items(sorted_list(items));
                return;
            }
            adapter.notifyDataSetChanged();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The legend lines, the color with the most bytes first. */
    private static List<LegendEntry> sorted_legend(java.util.Map<Integer, LegendEntry> legend)
    {
        final List<LegendEntry> result = new ArrayList<>(legend.values());
        Collections.sort(result, new java.util.Comparator<LegendEntry>()
        {
            @Override
            public int compare(LegendEntry a, LegendEntry b)
            {
                return Long.compare(b.bytes, a.bytes);
            }
        });
        return result;
    }

    /**
     * Returns a new list: first the summary and sort rows (as they are),
     * then the Files or Voice rows in the order the user picked.
     */
    private static List<Item> sorted_list(List<Item> items)
    {
        final List<Item> head = new ArrayList<>();
        final List<Item> rows = new ArrayList<>();
        for (Item item : items)
        {
            if ((item.type == ITEM_FILE) || (item.type == ITEM_VOICE))
            {
                rows.add(item);
            }
            else
            {
                head.add(item);
            }
        }
        sort_rows(rows);
        head.addAll(rows);
        return head;
    }

    /**
     * A reload builds new rows without sizes. This copies the details that
     * were already loaded (same message id) from the old rows into the new
     * ones, so the sizes do not disappear until load_details() is done again.
     */
    private static void copy_known_details(List<Item> old_items, List<Item> new_items)
    {
        final java.util.Map<Long, Item> old_by_id = new java.util.HashMap<>();
        for (Item old_item : old_items)
        {
            if ((old_item.message != null) && (old_item.size_total > 0))
            {
                old_by_id.put(old_item.message.id, old_item);
            }
        }
        for (Item item : new_items)
        {
            if (item.message == null)
            {
                continue;
            }
            final Item old_item = old_by_id.get(item.message.id);
            if (old_item == null)
            {
                continue;
            }
            item.filename = old_item.filename;
            item.title = old_item.title;
            item.mime = old_item.mime;
            item.source = old_item.source;
            item.size_total = old_item.size_total;
            item.meta = old_item.meta;
        }
    }

    /** Sorts the Files or Voice rows in the order the user picked. */
    private static void sort_rows(List<Item> rows)
    {
        Collections.sort(rows, new java.util.Comparator<Item>()
        {
            @Override
            public int compare(Item a, Item b)
            {
                if (sort_mode == SORT_LARGEST)
                {
                    return Long.compare(b.size_total, a.size_total);
                }
                if (sort_mode == SORT_SMALLEST)
                {
                    return Long.compare(a.size_total, b.size_total);
                }
                // newest first
                return Long.compare(b.timestamp, a.timestamp);
            }
        });
    }

    /** Tap on the sort button: next sort order, the list is sorted again right away. */
    private void on_sort_tap()
    {
        try
        {
            sort_mode = (sort_mode + 1) % SORT_MODES;
            final List<Item> head = new ArrayList<>();
            final List<Item> rows = new ArrayList<>();
            // all entries, also the ones the Files search hides right now
            for (Item item : adapter.all_items)
            {
                if ((item.type == ITEM_FILE) || (item.type == ITEM_VOICE))
                {
                    rows.add(item);
                }
                else
                {
                    head.add(item);
                }
            }
            sort_rows(rows);
            head.addAll(rows);
            adapter.set_items(head);
            list_view.scrollToPosition(0);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Time of an entry in the tabs, depending on the direction:
     * incoming = when it was received, outgoing = when it was sent.
     * If the received time is missing (0), the sent time is used.
     * The date in the rows and the "newest first" order both use this.
     */
    private static long tab_timestamp(Message m)
    {
        if ((m.direction == 0) && (m.rcvd_timestamp > 0))
        {
            return m.rcvd_timestamp;
        }
        return m.sent_timestamp;
    }

    /**
     * Short date: the time for today ("21:03"), then "Yesterday",
     * "Dec 10", or "Dec 10, 2025" in another year.
     */
    private static String short_date(Context context, long millis)
    {
        try
        {
            final java.util.Calendar day = java.util.Calendar.getInstance();
            day.setTimeInMillis(millis);
            final java.util.Calendar today = java.util.Calendar.getInstance();
            if (ChatUI.sameDay(day, today))
            {
                // today: the time says more than "Today"
                return ChatUI.time(context, millis);
            }
            today.add(java.util.Calendar.DAY_OF_YEAR, -1);
            if (ChatUI.sameDay(day, today))
            {
                return context.getString(R.string.chat_yesterday);
            }
            int flags = android.text.format.DateUtils.FORMAT_SHOW_DATE | android.text.format.DateUtils.FORMAT_ABBREV_MONTH;
            if (day.get(java.util.Calendar.YEAR) == today.get(java.util.Calendar.YEAR))
            {
                flags = flags | android.text.format.DateUtils.FORMAT_NO_YEAR;
            }
            else
            {
                flags = flags | android.text.format.DateUtils.FORMAT_SHOW_YEAR;
            }
            return android.text.format.DateUtils.formatDateTime(context, millis, flags);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return "";
    }

    // ------------------------------------------------------------------
    // tapping an entry
    // ------------------------------------------------------------------

    /**
     * Tap on an entry: images and videos open the viewer
     * (Android 6 and newer for encrypted videos), voice and other files open
     * in another app (voice plays with the play button of its row). Without a way to open the file,
     * the tap jumps to the message in the chat.
     * While messages are selected, a tap selects or unselects instead.
     */
    private void on_item_tap(View view, Item item)
    {
        try
        {
            if (select_mode_active())
            {
                toggle_selection(item);
                return;
            }
            if (item.kind == ChatUI.FT_KIND_IMAGE)
            {
                open_in_viewer(item, false);
                return;
            }
            if ((item.kind == ChatUI.FT_KIND_VIDEO) && ChatVideoPlayback.can_play(item.message.filename_fullpath))
            {
                // videos play inside TRIfA, encrypted ones without a decrypted copy.
                // They open in the same viewer as images, so a swipe goes on to the next image or video.
                stop_voice_players();
                open_in_viewer(item, true);
                return;
            }
            // every other file opens in another app: encrypted (incoming),
            // storage framework and normal files (outgoing) the same way.
            // Voice too: the play button of the row plays it, a tap on the
            // rest of the row opens it in another app.
            HelperFiletransfer.open_file_message(activity, item.message);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Opens an image or a video in the viewer, for all three kinds of storage. */
    private void open_in_viewer(final Item item, final boolean is_video)
    {
        final Intent intent = new Intent(activity, ImageviewerActivity.class);
        intent.putExtra(ImageviewerActivity.EXTRA_OPEN_AS_VIDEO, is_video);
        intent.putExtra("image_filename", item.message.filename_fullpath);
        if (item.group_message != null)
        {
            // group chat: the viewer needs the group id to swipe through the group's images,
            // the same extra the image in the group chat bubble uses
            intent.putExtra("group_identifier", item.group_message.group_identifier);
        }
        else
        {
            intent.putExtra("friend_pubkey", item.message.tox_friendpubkey);
        }
        if (item.source == ChatVoiceWaveformExtractor.SOURCE_SAF)
        {
            // same extra as the outgoing image bubble uses
            intent.putExtra("storage_frame_work", "1");
        }
        // shows the "Show in chat" button in the viewer
        intent.putExtra(ImageviewerActivity.EXTRA_SHOW_IN_CHAT_MESSAGE_ID, item.message.id);
        activity.startActivity(intent);
    }

    /** Long press on an entry: start selecting, like in the chat. */
    private void on_item_long_press(Item item)
    {
        try
        {
            if (select_mode_active())
            {
                toggle_selection(item);
                return;
            }
            stop_voice_players();
            start_selection(item);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Redraws the entries after the selection changed. */
    void refresh_selection()
    {
        try
        {
            adapter.notifyDataSetChanged();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Loads the shown tab again without the skeleton, for example after
     * messages were deleted or a new file arrived.
     */
    void reload_quietly(final long friendnum)
    {
        if (!is_showing_tab())
        {
            return;
        }
        load_generation++;
        final int generation = load_generation;
        final int tab = shown_tab;
        final Context app_context = activity.getApplicationContext();
        new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    final List<Item> items = build_items(app_context, tab, friendnum, group_id);
                    activity.runOnUiThread(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            if ((generation != load_generation) || (!is_showing_tab()))
                            {
                                return;
                            }
                            if (items.isEmpty())
                            {
                                show_items(tab, items);
                            }
                            else
                            {
                                // keep the sizes that are already known
                                copy_known_details(adapter.all_items, items);
                                if (tab != MessageListFragment.TAB_MEDIA)
                                {
                                    adapter.set_items(sorted_list(items));
                                }
                                else
                                {
                                    adapter.set_items(items);
                                }
                                schedule_details(generation, tab, items);
                            }
                        }
                    });
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        }, "chat_tab_panel_reload").start();
    }

    /**
     * Stops every voice player in the list. The players are the chat
     * voice player (ChatVoicePlayerView), one in each voice row.
     */
    private void stop_voice_players()
    {
        try
        {
            for (int i = 0; i < list_view.getChildCount(); i++)
            {
                final View row = list_view.getChildAt(i);
                final ChatVoicePlayerView player = row.findViewById(R.id.chat_tab_voice_player);
                if (player != null)
                {
                    player.onStop();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Frees the video thumbnails in RAM (the tab is left). */
    private void free_video_thumbnails()
    {
        wanted_video_paths.clear();
        ChatVideoThumbnailer.clear();
    }

    /** Stops a playing voice message (tab change, screen left). */
    void stop_playing()
    {
        stop_voice_players();
    }

    // ------------------------------------------------------------------
    // list adapter
    // ------------------------------------------------------------------

    private class PanelAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder>
            implements FastScroller.SectionIndexer
    {
        /** Bubble text of the fast scroller: the date of the entry. */
        @Override
        public CharSequence getSectionText(int position)
        {
            try
            {
                for (int i = position; i < items.size(); i++)
                {
                    if (items.get(i).message != null)
                    {
                        // the bubble shows what the list is sorted by
                        if ((sort_mode != SORT_NEWEST) && (items.get(i).type != ITEM_THUMB))
                        {
                            return ChatUI.ftSize(items.get(i).size_total);
                        }
                        return items.get(i).date;
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            return "";
        }

        /** What the list shows: all_items without the files the search hides. */
        private List<Item> items = new ArrayList<>();
        /** All entries of the tab, before the Files search. */
        private List<Item> all_items = new ArrayList<>();

        void set_items(List<Item> new_items)
        {
            all_items = new_items;
            items = filter_items(new_items);
            notifyDataSetChanged();
        }

        /** The search text changed: shows the matching files again. */
        void refilter()
        {
            items = filter_items(all_items);
            notifyDataSetChanged();
        }

        @Override
        public int getItemViewType(int position)
        {
            return items.get(position).type;
        }

        /** Stable id of a row: the message id, or a fixed id for the other rows. */
        @Override
        public long getItemId(int position)
        {
            final Item item = items.get(position);
            if (item.message != null)
            {
                return item.message.id;
            }
            if (item.type == ITEM_SUMMARY)
            {
                return ROW_ID_SUMMARY;
            }
            if (item.type == ITEM_SORT)
            {
                return ROW_ID_SORT;
            }
            // month sections: one id per position, below all other ids
            return ROW_ID_SECTION_BASE - position;
        }

        @Override
        public int getItemCount()
        {
            return items.size();
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type)
        {
            final LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            final int layout;
            switch (type)
            {
                case ITEM_SUMMARY:
                    layout = R.layout.chat_tab_item_summary;
                    break;
                case ITEM_SECTION:
                    layout = R.layout.chat_tab_item_section;
                    break;
                case ITEM_SORT:
                    layout = R.layout.chat_tab_item_sort;
                    break;
                case ITEM_THUMB:
                    layout = R.layout.chat_tab_item_thumb;
                    break;
                case ITEM_VOICE:
                    layout = R.layout.chat_tab_item_voice;
                    break;
                default:
                    layout = R.layout.chat_tab_item_file;
                    break;
            }
            return new RecyclerView.ViewHolder(inflater.inflate(layout, parent, false))
            {
            };
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position)
        {
            try
            {
                final Item item = items.get(position);
                final View view = holder.itemView;
                switch (item.type)
                {
                    case ITEM_SUMMARY:
                        bind_summary(view, item);
                        break;
                    case ITEM_SECTION:
                        ((TextView) view).setText(item.title);
                        break;
                    case ITEM_SORT:
                        bind_sort(view);
                        break;
                    case ITEM_THUMB:
                        bind_thumb(view, item);
                        break;
                    case ITEM_VOICE:
                        bind_voice(view, item);
                        break;
                    default:
                        bind_file(view, item);
                        break;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        private void bind_sort(View view)
        {
            final int label;
            if (sort_mode == SORT_LARGEST)
            {
                label = R.string.chat_tab_sort_largest;
            }
            else if (sort_mode == SORT_SMALLEST)
            {
                label = R.string.chat_tab_sort_smallest;
            }
            else
            {
                label = R.string.chat_tab_sort_newest;
            }
            ((TextView) view.findViewById(R.id.chat_tab_sort_text)).setText(label);
            view.findViewById(R.id.chat_tab_sort_button).setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    on_sort_tap();
                }
            });
        }

        /** A video tile comes back on screen without a new bind: ask for its thumbnail if needed. */
        @Override
        public void onViewAttachedToWindow(RecyclerView.ViewHolder holder)
        {
            super.onViewAttachedToWindow(holder);
            if (holder.getItemViewType() == ITEM_THUMB)
            {
                final Object path = holder.itemView.getTag(R.id.chat_tab_thumb_image);
                if ((path instanceof String) && (ChatVideoThumbnailer.cached((String) path) == null))
                {
                    schedule_video_thumb(holder.itemView, (String) path);
                }
            }
        }

        /** A video tile left the screen: its thumbnail is not needed any more. */
        @Override
        public void onViewDetachedFromWindow(RecyclerView.ViewHolder holder)
        {
            super.onViewDetachedFromWindow(holder);
            if (holder.getItemViewType() == ITEM_THUMB)
            {
                final Object path = holder.itemView.getTag(R.id.chat_tab_thumb_image);
                if (path instanceof String)
                {
                    wanted_video_paths.remove(path);
                }
            }
        }

        /** Tap, long press and the select circle of one entry. */
        private void bind_touch(final View view, final Item item)
        {
            final boolean select_mode = select_mode_active();
            final boolean selected = select_mode && is_selected(item);
            final ImageView mark = view.findViewById(R.id.chat_tab_select_mark);
            if (mark != null)
            {
                mark.setVisibility(select_mode ? View.VISIBLE : View.GONE);
                mark.setImageResource(selected ? R.drawable.chat_ic_select_on : R.drawable.chat_ic_select_off);
                mark.setImageTintList(android.content.res.ColorStateList.valueOf(
                        selected ? ChatUI.color(activity, R.color.chat_accent_text) :
                        ((item.type == ITEM_THUMB) ? android.graphics.Color.WHITE :
                         ChatUI.color(activity, R.color.chat_metadata))));
            }
            final View thumb_tint = view.findViewById(R.id.chat_tab_thumb_tint);
            if (thumb_tint != null)
            {
                thumb_tint.setVisibility(selected ? View.VISIBLE : View.GONE);
            }
            if ((item.type == ITEM_FILE) || (item.type == ITEM_VOICE))
            {
                // a selected row is tinted, the others show their divider
                if (selected)
                {
                    view.setBackgroundColor(ChatUI.color(activity, R.color.chat_selection));
                }
                else
                {
                    view.setBackgroundResource(R.drawable.chat_tab_row_bg);
                }
            }
            view.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    on_item_tap(view, item);
                }
            });
            view.setOnLongClickListener(new View.OnLongClickListener()
            {
                @Override
                public boolean onLongClick(View v)
                {
                    on_item_long_press(item);
                    return true;
                }
            });
        }

        private void bind_summary(View view, Item item)
        {
            // the total is gathered a bit later: show "..." until it is known
            ((TextView) view.findViewById(R.id.chat_tab_summary_size)).setText(
                    item.details_known ? ChatUI.ftSize(item.size_total) : "\u2026");
            ((TextView) view.findViewById(R.id.chat_tab_summary_text)).setText(item.summary_text);
            // the colored parts of the bar are as wide as the size they stand for
            final LinearLayout bar = view.findViewById(R.id.chat_tab_summary_bar);
            bar.removeAllViews();
            boolean first = true;
            for (java.util.Map.Entry<Integer, Long> segment : item.segments.entrySet())
            {
                final View part = new View(activity);
                final android.graphics.drawable.GradientDrawable shape =
                        new android.graphics.drawable.GradientDrawable();
                shape.setCornerRadius(ChatUI.dp(activity, SUMMARY_BAR_RADIUS_DP));
                shape.setColor(segment.getKey());
                part.setBackground(shape);
                final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1f, (float) segment.getValue()));
                if (!first)
                {
                    params.setMarginStart(ChatUI.dp(activity, SUMMARY_BAR_GAP_DP));
                }
                bar.addView(part, params);
                first = false;
            }

            // a tap on the card opens or closes the legend (colors, files, bytes)
            bind_legend(view, item);
            view.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    legend_open = !legend_open;
                    bind_legend(view, item);
                }
            });
        }

        /**
         * Fills the legend of the summary card: one line per color with the
         * name of the file kind, the number of files and the bytes.
         * It is shown only while legend_open is true and the sizes are known.
         */
        private void bind_legend(View view, Item item)
        {
            try
            {
                final LinearLayout legend_view = view.findViewById(R.id.chat_tab_summary_legend);
                final ImageView arrow = view.findViewById(R.id.chat_tab_summary_arrow);
                arrow.setRotation(legend_open ? LEGEND_ARROW_OPEN_ROTATION : 0f);
                legend_view.removeAllViews();
                if ((!legend_open) || (!item.details_known) || item.legend.isEmpty())
                {
                    legend_view.setVisibility(View.GONE);
                    return;
                }
                for (LegendEntry entry : item.legend)
                {
                    legend_view.addView(legend_line(entry));
                }
                legend_view.setVisibility(View.VISIBLE);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        /**
         * One legend line: color square, then the name with the number of files
         * below it ("12 files"), and the bytes on the right.
         * The two numbers are never next to each other, so they can not look
         * like one number, no matter how large the font size of the phone is.
         */
        private View legend_line(LegendEntry entry)
        {
            final LinearLayout line = new LinearLayout(activity);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(android.view.Gravity.CENTER_VERTICAL);
            line.setPadding(0, ChatUI.dp(activity, LEGEND_ROW_GAP_DP), 0, 0);

            final View square = new View(activity);
            final android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
            shape.setCornerRadius(ChatUI.dp(activity, LEGEND_SQUARE_RADIUS_DP));
            shape.setColor(entry.color);
            square.setBackground(shape);
            final int square_size = ChatUI.dp(activity, LEGEND_SQUARE_DP);
            line.addView(square, new LinearLayout.LayoutParams(square_size, square_size));

            // name and number of files, takes all the space the bytes do not need
            final LinearLayout name_column = new LinearLayout(activity);
            name_column.setOrientation(LinearLayout.VERTICAL);
            name_column.addView(legend_text(activity.getString(entry.label), R.color.chat_text, LEGEND_TEXT_SP));
            final String files_text = activity.getResources().getQuantityString(
                    R.plurals.picker_n_files, entry.files, entry.files);
            name_column.addView(legend_text(files_text, R.color.chat_metadata, LEGEND_COUNT_TEXT_SP));
            final LinearLayout.LayoutParams name_params = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            name_params.setMarginStart(ChatUI.dp(activity, LEGEND_NAME_GAP_DP));
            line.addView(name_column, name_params);

            final TextView bytes = legend_text(ChatUI.ftSize(entry.bytes), R.color.chat_text, LEGEND_TEXT_SP);
            bytes.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            bytes.setMaxLines(1);
            final LinearLayout.LayoutParams bytes_params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bytes_params.setMarginStart(ChatUI.dp(activity, LEGEND_BYTES_GAP_DP));
            line.addView(bytes, bytes_params);
            return line;
        }

        private TextView legend_text(String text, int color_res, float size_sp)
        {
            final TextView view = new TextView(activity);
            view.setText(text);
            view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, size_sp);
            view.setTextColor(ChatUI.color(activity, color_res));
            return view;
        }

        private void bind_thumb(View view, final Item item)
        {
            final ImageView kind_icon = view.findViewById(R.id.chat_tab_thumb_kind);
            final ImageView image = view.findViewById(R.id.chat_tab_thumb_image);
            // the play mark sits in the middle, so it is only shown on top of a video
            // thumbnail (see show_video_thumb). Without one, the video icon is there.
            view.findViewById(R.id.chat_tab_thumb_play).setVisibility(View.GONE);
            // small lock for files that are stored in the encrypted VFS
            final View vfs_mark = view.findViewById(R.id.chat_tab_thumb_vfs);
            if (vfs_mark != null)
            {
                final boolean in_vfs = (item.source == ChatVoiceWaveformExtractor.SOURCE_VFS);
                vfs_mark.setVisibility(in_vfs ? View.VISIBLE : View.GONE);
            }
            kind_icon.setImageResource(ChatUI.ftTypeIcon(item.mime, item.filename));
            if (item.kind == ChatUI.FT_KIND_IMAGE)
            {
                // images show the real picture, from wherever the file is
                view.setTag(R.id.chat_tab_thumb_image, null);
                view.setBackgroundResource(R.drawable.chat_thumb_bg);
                kind_icon.setVisibility(View.GONE);
                image.setVisibility(View.VISIBLE);
                final int load_size = ChatUI.dp(activity, THUMB_LOAD_DP);
                final Object model;
                if (item.source == ChatVoiceWaveformExtractor.SOURCE_SAF)
                {
                    model = android.net.Uri.parse(item.message.filename_fullpath);
                }
                else if (item.source == ChatVoiceWaveformExtractor.SOURCE_FILE)
                {
                    model = new java.io.File(item.message.filename_fullpath);
                }
                else
                {
                    model = new info.guardianproject.iocipher.File(item.message.filename_fullpath);
                }
                GlideApp.with(activity).
                        load(model).
                        diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                        override(load_size, load_size).
                        centerCrop().
                        into(image);
            }
            else
            {
                // videos: a colored tile with the video icon, until the thumbnail
                // (one frame of the video) is ready, see schedule_video_thumb()
                // a reused tile may still wait for an image: stop that load first
                GlideApp.with(activity).clear(image);
                image.setImageDrawable(null);
                image.setVisibility(View.GONE);
                final android.graphics.drawable.GradientDrawable tile =
                        new android.graphics.drawable.GradientDrawable();
                tile.setCornerRadius(ChatUI.dp(activity, THUMB_RADIUS_DP));
                tile.setColor(ChatUI.ftTypeColor(item.mime, item.filename));
                view.setBackground(tile);
                kind_icon.setImageTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE));
                kind_icon.setVisibility(View.VISIBLE);

                final String path = item.message.filename_fullpath;
                view.setTag(R.id.chat_tab_thumb_image, path);
                final android.graphics.Bitmap ready = ChatVideoThumbnailer.cached(path);
                if (ready != null)
                {
                    show_video_thumb(view, ready);
                }
                else
                {
                    schedule_video_thumb(view, path);
                }
            }
            bind_touch(view, item);
        }

        /** Shows the video thumbnail in the tile, under the play icon. */
        private void show_video_thumb(View view, android.graphics.Bitmap bitmap)
        {
            final ImageView image = view.findViewById(R.id.chat_tab_thumb_image);
            final ImageView kind_icon = view.findViewById(R.id.chat_tab_thumb_kind);
            view.setBackgroundResource(R.drawable.chat_thumb_bg);
            kind_icon.setVisibility(View.GONE);
            image.setImageBitmap(bitmap);
            image.setVisibility(View.VISIBLE);
            view.findViewById(R.id.chat_tab_thumb_play).setVisibility(View.VISIBLE);
        }

        /**
         * Asks for the thumbnail of a video tile a moment later, and only if
         * the tile is still on screen and still shows the same video.
         * Tags on the tile: R.id.chat_tab_thumb_image = file path of the video,
         * R.id.chat_tab_thumb_play = the waiting request (to cancel it).
         */
        private void schedule_video_thumb(final View view, final String path)
        {
            try
            {
                if ((path == null) || (!ChatVideoThumbnailer.supported()) || ChatVideoThumbnailer.has_failed(path))
                {
                    return;
                }
                final Runnable waiting = (Runnable) view.getTag(R.id.chat_tab_thumb_play);
                if (waiting != null)
                {
                    view.removeCallbacks(waiting);
                }
                final Runnable load = new Runnable()
                {
                    @Override
                    public void run()
                    {
                        view.setTag(R.id.chat_tab_thumb_play, null);
                        if ((!view.isAttachedToWindow()) || (!path.equals(view.getTag(R.id.chat_tab_thumb_image))))
                        {
                            // scrolled away or shows another file now
                            return;
                        }
                        wanted_video_paths.add(path);
                        ChatVideoThumbnailer.request(activity, path, ChatUI.dp(activity, THUMB_LOAD_DP),
                                                     new ChatVideoThumbnailer.Wanted()
                                                     {
                                                         @Override
                                                         public boolean still_wanted(String p)
                                                         {
                                                             return wanted_video_paths.contains(p);
                                                         }
                                                     }, new ChatVideoThumbnailer.Callback()
                                                     {
                                                         @Override
                                                         public void on_thumbnail(String p, android.graphics.Bitmap bitmap)
                                                         {
                                                             wanted_video_paths.remove(p);
                                                             // the tile may show another file by now
                                                             if ((bitmap != null) &&
                                                                 p.equals(view.getTag(R.id.chat_tab_thumb_image)))
                                                             {
                                                                 show_video_thumb(view, bitmap);
                                                             }
                                                         }
                                                     });
                    }
                };
                view.setTag(R.id.chat_tab_thumb_play, load);
                view.postDelayed(load, VIDEO_THUMB_DELAY_MS);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        private void bind_file(View view, final Item item)
        {
            ChatUI.ftBindIcon((ImageView) view.findViewById(R.id.chat_tab_file_icon), item.mime, item.filename);
            final TextView name_view = view.findViewById(R.id.chat_tab_file_name);
            final TextView meta_view = view.findViewById(R.id.chat_tab_file_meta);
            final TextView date_view = view.findViewById(R.id.chat_tab_file_date);
            // same text sizes as the file card in the chat
            ChatFtOutgoingCard.apply_text_size(name_view, meta_view);
            date_view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,
                                  ChatFtOutgoingCard.file_meta_text_size_sp());
            name_view.setText(item.title);
            meta_view.setText(item.meta);
            date_view.setText(item.date);
            bind_touch(view, item);
        }

        private void bind_voice(final View view, final Item item)
        {
            // meta line: "size - who" (the size comes a bit later, see apply_details)
            ((TextView) view.findViewById(R.id.chat_tab_voice_meta)).setText(item.meta);
            ((TextView) view.findViewById(R.id.chat_tab_voice_date)).setText(item.date);

            // the same voice player as the voice bubble in the chat: play button,
            // wave, time and speed. Only a new voice message resets it, so a
            // redraw of the same row does not stop the playback.
            final ChatVoicePlayerView player = view.findViewById(R.id.chat_tab_voice_player);
            final String path = item.message.filename_fullpath;
            if ((path != null) && (!path.equals(player.getTag())))
            {
                player.setTag(path);
                player.resetToIdleState();
                player.refreshPlayer(path);
            }
            bind_touch(view, item);
        }
    }
}
