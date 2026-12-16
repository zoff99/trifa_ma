package com.zoffcc.applications.trifa;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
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
import static com.zoffcc.applications.trifa.MainActivity.VFS_ENCRYPT;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_CONTROL.TOX_FILE_CONTROL_CANCEL;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_FILE;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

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

    /** Number of columns of the media grid. */
    private static final int MEDIA_COLUMNS = 3;

    /** Number of grey rows in the loading skeleton. */
    private static final int SKELETON_ROWS = 7;
    private static final int SKELETON_THUMBS = 9;

    /** Size of a grid thumbnail in dp (only used as a load limit). */
    private static final int THUMB_LOAD_DP = 150;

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
        String date = "";
        String date_time = "";
        int kind = ChatUI.FT_KIND_OTHER;
        String filename = "";
        long size_total = 0;
        long size_video = 0;
        long size_image = 0;
        int count = 0;
    }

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
    private int load_generation = 0;
    private int shown_tab = MessageListFragment.TAB_ALL;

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
        list_view.setAdapter(adapter);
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
            final List<Message> all = orma.selectFromMessage().
                    tox_friendpubkeyEq(friend_pubkey).
                    TRIFA_MESSAGE_TYPEEq(TRIFA_MSG_FILE.value).
                    orderBySent_timestampAsc().
                    orderBySent_timestamp_msAsc().
                    toList();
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

    // ------------------------------------------------------------------
    // show and hide
    // ------------------------------------------------------------------

    /** Shows the panel for one tab (Media, Files or Voice) and loads it. */
    void show_tab(final int tab, final long friendnum)
    {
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
                    final List<Item> items = build_items(app_context, tab, friendnum);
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
        load_generation++;
        panel.setVisibility(View.GONE);
        empty_view.setVisibility(View.GONE);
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
    // loading and empty states
    // ------------------------------------------------------------------

    private void show_loading(int tab)
    {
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

    private static List<Item> build_items(Context context, int tab, long friendnum)
    {
        final List<Item> items = new ArrayList<>();
        final List<Message> files = query_finished_files(tox_friend_get_public_key__wrapper(friendnum));
        // newest first
        Collections.reverse(files);

        final List<Item> rows = new ArrayList<>();
        for (Message m : files)
        {
            if (MessageListFragment.tab_of_file_message(context, m) != tab)
            {
                continue;
            }
            final String filename = ChatFtOutgoingCard.filename_of(context, m.filename_fullpath,
                                                                   m.storage_frame_work, m.filetransfer_id);
            final String mime = ChatFtOutgoingCard.mime_of(context, m.filename_fullpath, m.storage_frame_work,
                                                           filename);
            final long size = ChatFtOutgoingCard.filesize_of(m.filetransfer_id, 0, m.filename_fullpath,
                                                             m.storage_frame_work);
            final long timestamp = ChatUI.messageTimestamp(m);
            final String who = (m.direction != 0) ? context.getString(R.string.chat_you) :
                               get_friend_name_from_pubkey(m.tox_friendpubkey);

            final Item item = new Item();
            item.message = m;
            item.filename = filename;
            item.mime = mime;
            item.kind = ChatUI.ftKind(mime, filename);
            item.title = filename;
            item.size_total = size;
            item.date = short_date(context, timestamp, false);
            item.date_time = short_date(context, timestamp, true);
            item.who = who;
            item.meta = ChatUI.ftSize(size) + " \u00B7 " + who;
            item.type = (tab == MessageListFragment.TAB_MEDIA) ? ITEM_THUMB :
                        (tab == MessageListFragment.TAB_VOICE) ? ITEM_VOICE : ITEM_FILE;
            // the month is kept in "count" for the grid sections
            item.count = (int) (timestamp / 1000L);
            rows.add(item);
        }

        if (tab != MessageListFragment.TAB_MEDIA)
        {
            return rows;
        }

        // media: summary card first, then one section per month
        final Item summary = new Item();
        summary.type = ITEM_SUMMARY;
        for (Item row : rows)
        {
            summary.count++;
            summary.size_total += row.size_total;
            if (row.kind == ChatUI.FT_KIND_VIDEO)
            {
                summary.size_video += row.size_total;
            }
            else
            {
                summary.size_image += row.size_total;
            }
        }
        items.add(summary);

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
        return items;
    }

    /**
     * Short date like the blueprint: "Today", "Yesterday", "Dec 10", or
     * "Dec 10, 2025" in another year. With_time adds the time for today.
     */
    private static String short_date(Context context, long millis, boolean with_time)
    {
        try
        {
            final java.util.Calendar day = java.util.Calendar.getInstance();
            day.setTimeInMillis(millis);
            final java.util.Calendar today = java.util.Calendar.getInstance();
            if (ChatUI.sameDay(day, today))
            {
                final String label = context.getString(R.string.chat_today);
                return with_time ? (label + " " + ChatUI.time(context, millis)) : label;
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

    private void open_item(Item item)
    {
        try
        {
            if ((item.kind == ChatUI.FT_KIND_IMAGE) && VFS_ENCRYPT)
            {
                final Intent intent = new Intent(activity, ImageviewerActivity.class);
                intent.putExtra("image_filename", item.message.filename_fullpath);
                intent.putExtra("friend_pubkey", item.message.tox_friendpubkey);
                activity.startActivity(intent);
                return;
            }
            listener.on_jump_to_message(item.message.id);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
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

        private List<Item> items = new ArrayList<>();

        void set_items(List<Item> new_items)
        {
            items = new_items;
            notifyDataSetChanged();
        }

        @Override
        public int getItemViewType(int position)
        {
            return items.get(position).type;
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

        private void bind_summary(View view, Item item)
        {
            ((TextView) view.findViewById(R.id.chat_tab_summary_size)).setText(ChatUI.ftSize(item.size_total));
            ((TextView) view.findViewById(R.id.chat_tab_summary_text)).setText(
                    activity.getString(R.string.chat_tab_media_summary, item.count));
            // the two colored parts of the bar are as wide as the size they stand for
            final float video = Math.max(1f, (float) item.size_video);
            final float image = Math.max(1f, (float) item.size_image);
            ((LinearLayout.LayoutParams) view.findViewById(R.id.chat_tab_summary_video).getLayoutParams()).weight = video;
            ((LinearLayout.LayoutParams) view.findViewById(R.id.chat_tab_summary_image).getLayoutParams()).weight = image;
            view.findViewById(R.id.chat_tab_summary_bar).requestLayout();
        }

        private void bind_thumb(View view, final Item item)
        {
            final ImageView kind_icon = view.findViewById(R.id.chat_tab_thumb_kind);
            final ImageView image = view.findViewById(R.id.chat_tab_thumb_image);
            final View play = view.findViewById(R.id.chat_tab_thumb_play);
            final boolean is_video = (item.kind == ChatUI.FT_KIND_VIDEO);
            play.setVisibility(is_video ? View.VISIBLE : View.GONE);
            kind_icon.setImageResource(ChatUI.ftTypeIcon(item.mime, item.filename));
            if ((item.kind == ChatUI.FT_KIND_IMAGE) && VFS_ENCRYPT)
            {
                // images show the real picture, loaded from the encrypted storage
                view.setBackgroundResource(R.drawable.chat_thumb_bg);
                kind_icon.setVisibility(View.GONE);
                image.setVisibility(View.VISIBLE);
                final int load_size = ChatUI.dp(activity, THUMB_LOAD_DP);
                GlideApp.with(activity).
                        load(new info.guardianproject.iocipher.File(item.message.filename_fullpath)).
                        diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                        override(load_size, load_size).
                        centerCrop().
                        into(image);
            }
            else
            {
                // videos have no picture yet: a colored tile with the video icon
                image.setImageDrawable(null);
                image.setVisibility(View.GONE);
                final android.graphics.drawable.GradientDrawable tile =
                        new android.graphics.drawable.GradientDrawable();
                tile.setCornerRadius(ChatUI.dp(activity, THUMB_RADIUS_DP));
                tile.setColor(ChatUI.ftTypeColor(item.mime, item.filename));
                view.setBackground(tile);
                kind_icon.setImageTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE));
                kind_icon.setVisibility(View.VISIBLE);
            }
            view.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    open_item(item);
                }
            });
        }

        private void bind_file(View view, final Item item)
        {
            ChatUI.ftBindIcon((ImageView) view.findViewById(R.id.chat_tab_file_icon), item.mime, item.filename);
            ((TextView) view.findViewById(R.id.chat_tab_file_name)).setText(item.title);
            ((TextView) view.findViewById(R.id.chat_tab_file_meta)).setText(item.meta);
            ((TextView) view.findViewById(R.id.chat_tab_file_date)).setText(item.date);
            view.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    open_item(item);
                }
            });
        }

        private void bind_voice(final View view, final Item item)
        {
            ((TextView) view.findViewById(R.id.chat_tab_voice_meta)).setText(item.who + " \u00B7 " + item.date_time);
            final ChatVoiceWaveformView wave = view.findViewById(R.id.chat_tab_voice_wave);
            final TextView duration = view.findViewById(R.id.chat_tab_voice_duration);
            final String path = item.message.filename_fullpath;

            // start empty, the real wave and duration come from the extractor
            view.setTag(path);
            wave.setPeaks(null);
            wave.setPlayed(0f);
            duration.setText(R.string.chat_voice_time_unknown);
            ChatVoiceWaveformExtractor.loadAsync(activity, path, new ChatVoiceWaveformExtractor.Callback()
            {
                @Override
                public void onReady(ChatVoiceWaveformExtractor.WaveformData data)
                {
                    // the row may show another voice message by now
                    if ((data == null) || (path == null) || (!path.equals(view.getTag())))
                    {
                        return;
                    }
                    wave.setPeaks(data.peaks);
                    if (data.duration_ms > 0)
                    {
                        duration.setText(ChatVoicePlayerView.format_time(data.duration_ms));
                    }
                }
            });

            // the wave would eat the tap for scrubbing: here a tap opens the message
            wave.setOnTouchListener(new View.OnTouchListener()
            {
                @Override
                public boolean onTouch(View v, MotionEvent event)
                {
                    if (event.getAction() == MotionEvent.ACTION_UP)
                    {
                        view.performClick();
                    }
                    return true;
                }
            });
            view.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    open_item(item);
                }
            });
        }
    }
}
