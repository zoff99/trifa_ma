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

import android.os.SystemClock;
import android.content.Context;
import android.util.Log;
import android.util.SparseArray;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.view.ViewGroup;

import com.l4digital.fastscroll.FastScroller;
import com.zoffcc.applications.sorm.Message;

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.UiFormat.only_date_time_format;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MESSAGE_PAGING_LOAD_ALL_HASH;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_TYPE_TEXT;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MESSAGE_PAGING_SHOW_NEWER_HASH;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MESSAGE_PAGING_SHOW_OLDER_HASH;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_FILE;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_SYSTEM_MESSAGE_PEER_PUBKEY;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_CONTROL.TOX_FILE_CONTROL_CANCEL;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_CONTROL.TOX_FILE_CONTROL_PAUSE;

/*
 *
 * HINT: in this class we decide what type of message/filetransfer view is actually shown
 *
 */
public class MessagelistAdapter extends RecyclerView.Adapter implements FastScroller.SectionIndexer
{
    private static final String TAG = "trifa.MessagelistAdptr";

    private final List<com.zoffcc.applications.sorm.Message> messagelistitems;
    // HINT: precomputed per-position date headers (null value = no header shown at this position)
    private final SparseArray<String> date_header_cache = new SparseArray<>();
    /** Milliseconds of one day, for the day number in recompute_all_date_headers(). */
    private static final long MILLIS_PER_DAY = 24L * 60L * 60L * 1000L;
    // HINT: lazy per-position cache for the "text consists only of emojis" check
    private final SparseArray<Boolean> only_emojis_cache = new SparseArray<>();
    private Context context;
    // ids of the long messages that the user has opened
    private final Set<Long> open_messages = new HashSet<>();
    long getSectionText_message_object_ts = -1L;
    long getSectionText_message_object_ts2 = -1L;
    String getSectionText_message_object_ts_string = " ";
    String getSectionText_message_object_ts_string2 = " ";


    public MessagelistAdapter(Context context, List<com.zoffcc.applications.sorm.Message> items)
    {
        Log.i(TAG, "MessagelistAdapter");

        this.messagelistitems = items;
        this.context = context;
    }

    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType)
    {
        // Log.i(TAG, "MessageListHolder");

        View view = null;

        switch (viewType)
        {
            case Message_model.PAGING_NEWER:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_paging_newer, parent,
                                                                        false);
                return new MessageListHolder_paging(view, this.context);
            case Message_model.PAGING_OLDER:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_paging_older, parent,
                                                                        false);
                return new MessageListHolder_paging(view, this.context);
            case Message_model.TEXT_INCOMING_NOT_READ:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_entry_read_compact,
                                                                        parent, false);
                return new MessageListHolder_text_incoming_not_read(view, this.context);
            case Message_model.TEXT_INCOMING_HAVE_READ:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_entry_read_compact, parent,
                                                                        false);
                // return new MessageListHolder_text_incoming_read___unused___(view, this.context);
                return new MessageListHolder_error(view, this.context);

            case Message_model.TEXT_OUTGOING_NOT_READ:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_self_entry_compact,
                                                                        parent, false);
                return new MessageListHolder_text_outgoing_not_read(view, this.context);
            case Message_model.TEXT_OUTGOING_HAVE_READ:
                view = LayoutInflater.from(parent.getContext()).inflate(
                        R.layout.message_list_self_entry_read_compact, parent, false);
                return new MessageListHolder_text_outgoing_read(view, this.context);

            case Message_model.FILE_INCOMING_STATE_CANCEL:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_ft_incoming_compact,
                                                                        parent, false);
                return new MessageListHolder_file_incoming_state_cancel(view, this.context);
            case Message_model.FILE_INCOMING_STATE_PAUSE_HAS_ACCEPTED:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_ft_incoming_compact, parent,
                                                                        false);
                return new MessageListHolder_file_incoming_state_pause_has_accepted(view, this.context);
            case Message_model.FILE_INCOMING_STATE_PAUSE_NOT_YET_ACCEPTED:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_ft_incoming_compact, parent,
                                                                        false);
                return new MessageListHolder_file_incoming_state_pause_not_yet_accepted(view, this.context);
            case Message_model.FILE_INCOMING_STATE_RESUME:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_ft_incoming_ongoing, parent,
                                                                        false);
                return new MessageListHolder_file_incoming_state_resume(view, this.context);

            case Message_model.FILE_OUTGOING_STATE_CANCEL:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_ft_outgoing_compact,
                                                                        parent, false);
                return new MessageListHolder_file_outgoing_state_cancel(view, this.context);
            case Message_model.FILE_OUTGOING_STATE_PAUSE_HAS_ACCEPTED:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_ft_outgoing_compact, parent,
                                                                        false);
                return new MessageListHolder_file_outgoing_state_pause_has_accepted(view, this.context);
            case Message_model.FILE_OUTGOING_STATE_PAUSE_NOT_YET_ACCEPTED:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_ft_outgoing_compact, parent,
                                                                        false);
                return new MessageListHolder_file_outgoing_state_pause_not_yet_accepted(view, this.context);
            case Message_model.FILE_OUTGOING_STATE_PAUSE_NOT_YET_STARTED:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_ft_outgoing_compact, parent,
                                                                        false);
                return new MessageListHolder_file_outgoing_state_pause_not_yet_started(view, this.context);
            case Message_model.FILE_OUTGOING_STATE_RESUME:
                view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_ft_outgoing_ongoing, parent,
                                                                        false);
                return new MessageListHolder_file_outgoing_state_resume(view, this.context);
        }

        view = LayoutInflater.from(parent.getContext()).inflate(R.layout.message_list_error, parent, false);
        return new MessageListHolder_error(view, this.context);
    }

    // used by the swipe-to-quote callback: read the item at a position safely
    public com.zoffcc.applications.sorm.Message get_message_item(int position)
    {
        return ChatUI.item_at(this.messagelistitems, position);
    }

    @Override
    public int getItemViewType(int position)
    {
        Message my_msg = (Message) this.messagelistitems.get(position);

        if (my_msg.TRIFA_MESSAGE_TYPE == TRIFA_MSG_FILE.value)
        {
            // FILE -------------
            if (my_msg.direction == 0)
            {
                // incoming file -----------
                if (my_msg.state == TOX_FILE_CONTROL_CANCEL.value)
                {
                    // ------- STATE: CANCEL / FINISHED -------------
                    return Message_model.FILE_INCOMING_STATE_CANCEL;
                    // ------- STATE: CANCEL / FINISHED -------------
                }
                else if (my_msg.state == TOX_FILE_CONTROL_PAUSE.value)
                {
                    // ------- STATE: PAUSE -------------
                    if (my_msg.ft_accepted == false)
                    {
                        // not yet accepted
                        return Message_model.FILE_INCOMING_STATE_PAUSE_NOT_YET_ACCEPTED;
                        // not yet accepted
                    }
                    else
                    {
                        // has accepted
                        return Message_model.FILE_INCOMING_STATE_PAUSE_HAS_ACCEPTED;
                        // has accepted
                    }
                    // ------- STATE: PAUSE -------------
                }
                else
                {
                    // ------- STATE: RESUME -------------
                    return Message_model.FILE_INCOMING_STATE_RESUME;
                    // ------- STATE: RESUME -------------
                }
            }
            else
            {
                return outgoing_file_view_type(my_msg);
            }
            // FILE -------------
        }
        else
        {
            return text_view_type(my_msg);
            // TEXT -------------
        }

        // return Message_model.ERROR_UNKNOWN;
    }

    /** Part of getItemViewType(): returns the view type of a text message row. */
    private int text_view_type(final Message my_msg)
    {
        // TEXT -------------
        if ((my_msg.tox_friendpubkey.equals(TRIFA_SYSTEM_MESSAGE_PEER_PUBKEY)) && (

                ((my_msg.msg_idv3_hash.equals(MESSAGE_PAGING_SHOW_OLDER_HASH)) ||
                 (my_msg.msg_idv3_hash.equals(MESSAGE_PAGING_SHOW_NEWER_HASH)) ||
                 (my_msg.msg_idv3_hash.equals(MESSAGE_PAGING_LOAD_ALL_HASH)))

        ))
        {
            if (my_msg.msg_idv3_hash.equals(MESSAGE_PAGING_SHOW_NEWER_HASH))
            {
                return Message_model.PAGING_NEWER;
            }
            else
            {
                // "older" and "load all" dummy entries both use the "older" layout
                return Message_model.PAGING_OLDER;
            }
        }
        else if (my_msg.direction == 0)
        {
            // msg to me
            if (my_msg.read)
            {
                // has read
                return Message_model.TEXT_INCOMING_HAVE_READ;
            }
            else
            {
                // not yet read
                return Message_model.TEXT_INCOMING_NOT_READ;
            }
            // msg to me
        }
        else
        {
            // msg from me
            if (my_msg.read)
            {
                // has read
                return Message_model.TEXT_OUTGOING_HAVE_READ;
            }
            else
            {
                // not yet read
                return Message_model.TEXT_OUTGOING_NOT_READ;
            }
            // msg from me
        }
    }

    /** Part of getItemViewType(): returns the view type of an outgoing file row. */
    private int outgoing_file_view_type(final Message my_msg)
    {
        // outgoing file -----------
        if (my_msg.state == TOX_FILE_CONTROL_CANCEL.value)
        {
            // ------- STATE: CANCEL / FINISHED -------------
            return Message_model.FILE_OUTGOING_STATE_CANCEL;
            // ------- STATE: CANCEL / FINISHED -------------
        }
        else if (my_msg.state == TOX_FILE_CONTROL_PAUSE.value)
        {
            // ------- STATE: PAUSE -------------
            if (my_msg.ft_accepted == false)
            {
                if (my_msg.ft_outgoing_started == false)
                {
                    return Message_model.FILE_OUTGOING_STATE_PAUSE_NOT_YET_STARTED;
                }
                else
                {
                    // not yet accepted
                    return Message_model.FILE_OUTGOING_STATE_PAUSE_NOT_YET_ACCEPTED;
                    // not yet accepted
                }
            }
            else
            {
                // has accepted
                return Message_model.FILE_OUTGOING_STATE_PAUSE_HAS_ACCEPTED;
                // has accepted
            }
            // ------- STATE: PAUSE -------------
        }
        else
        {
            // ------- STATE: RESUME -------------
            return Message_model.FILE_OUTGOING_STATE_RESUME;
            // ------- STATE: RESUME -------------
        }
    }

    @Override
    public void onViewDetachedFromWindow(RecyclerView.ViewHolder holder)
    {
        try
        {
            ((MessageListHolder_file_outgoing_state_cancel) holder).DetachedFromWindow(false);
        }
        catch(Exception e)
        {
        }

        try
        {
            ((MessageListHolder_file_incoming_state_cancel) holder).DetachedFromWindow(false);
        }
        catch(Exception e1)
        {
        }

        super.onViewDetachedFromWindow(holder);
    }

    @Override
    public void onBindViewHolder(RecyclerView.ViewHolder holder, int position)
    {
        // Log.i(TAG, "onBindViewHolder:position=" + position);

        try
        {
            Message m2 = (Message) this.messagelistitems.get(position);

            bind_row_by_type(holder, position, m2);
        }
        catch (Exception e)
        {
            // Log.i(TAG, "onBindViewHolder:EE1:" + e.getMessage());
            e.printStackTrace();
            try
            {
                ((MessageListHolder_error) holder).bindMessageList(null);
            }
            catch (Exception e22)
            {
                e22.printStackTrace();
                Log.i(TAG, "onBindViewHolder:EE22:" + e.getMessage());
            }
        }
    }

    /** Part of onBindViewHolder(): binds a message row by its type. */
    private void bind_row_by_type(final RecyclerView.ViewHolder holder, final int position, final Message m2) throws Exception
    {
        switch (getItemViewType(position))
        {
            case Message_model.PAGING_NEWER:
                ((MessageListHolder_paging) holder).bindMessageList(m2);
                break;
            case Message_model.PAGING_OLDER:
                ((MessageListHolder_paging) holder).bindMessageList(m2);
                break;
            case Message_model.TEXT_INCOMING_NOT_READ:
                ((MessageListHolder_text_incoming_not_read) holder).bindMessageList(m2);
                break;
            case Message_model.TEXT_INCOMING_HAVE_READ:
                //((MessageListHolder_text_incoming_read___unused___) holder).bindMessageList(m2);
                break;
            case Message_model.TEXT_OUTGOING_NOT_READ:
                ((MessageListHolder_text_outgoing_not_read) holder).bindMessageList(m2);
                break;
            case Message_model.TEXT_OUTGOING_HAVE_READ:
                ((MessageListHolder_text_outgoing_read) holder).bindMessageList(m2);
                break;

            case Message_model.FILE_INCOMING_STATE_CANCEL:
                ((MessageListHolder_file_incoming_state_cancel) holder).bindMessageList(m2);
                break;
            case Message_model.FILE_INCOMING_STATE_PAUSE_HAS_ACCEPTED:
                ((MessageListHolder_file_incoming_state_pause_has_accepted) holder).bindMessageList(m2);
                break;
            case Message_model.FILE_INCOMING_STATE_PAUSE_NOT_YET_ACCEPTED:
                ((MessageListHolder_file_incoming_state_pause_not_yet_accepted) holder).bindMessageList(m2);
                break;
            case Message_model.FILE_INCOMING_STATE_RESUME:
                ((MessageListHolder_file_incoming_state_resume) holder).bindMessageList(m2);
                break;

            case Message_model.FILE_OUTGOING_STATE_CANCEL:
                ((MessageListHolder_file_outgoing_state_cancel) holder).bindMessageList(m2);
                break;
            case Message_model.FILE_OUTGOING_STATE_PAUSE_HAS_ACCEPTED:
                ((MessageListHolder_file_outgoing_state_pause_has_accepted) holder).bindMessageList(m2);
                break;
            case Message_model.FILE_OUTGOING_STATE_PAUSE_NOT_YET_ACCEPTED:
                ((MessageListHolder_file_outgoing_state_pause_not_yet_accepted) holder).bindMessageList(m2);
                break;
            case Message_model.FILE_OUTGOING_STATE_PAUSE_NOT_YET_STARTED:
                ((MessageListHolder_file_outgoing_state_pause_not_yet_started) holder).bindMessageList(m2);
                break;
            case Message_model.FILE_OUTGOING_STATE_RESUME:
                ((MessageListHolder_file_outgoing_state_resume) holder).bindMessageList(m2);
                break;

            default:
                ((MessageListHolder_error) holder).bindMessageList(null);
                break;
        }
        ChatUI.decorate(holder.itemView, getItemViewType(position), (m2.direction != 0 || m2.msg_version == 1 ? m2.sent_timestamp : m2.rcvd_timestamp), m2.direction != 0,
                        m2.read, m2.msg_at_relay, m2.sent_push > 0, MainActivity.selected_messages.contains(m2.id) || ComposerEdit.is_editing(m2.id), false, false, 0,
                        m2.tox_friendpubkey);
        if (m2.TRIFA_MESSAGE_TYPE == TRIFA_MSG_TYPE_TEXT.value)
        {
            ChatUI.show_edited_mark(holder.itemView, MessageEditMarks.get(m2));
            ChatBubbleLine.show_reactions(holder.itemView, m2);
        }
        MessageFold.bind(holder.itemView, m2.id, open_messages);
        if (getItemViewType(position) != Message_model.PAGING_OLDER && getItemViewType(position) != Message_model.PAGING_NEWER)
        {
            ChatUI.bindDate(holder.itemView, getDateHeaderText(position), position > 0 ? getDateHeaderText(position - 1) : null,
                            (m2.direction != 0 || m2.msg_version == 1 ? m2.sent_timestamp : m2.rcvd_timestamp), m2.direction != 0);
            final Message previous_message = (position > 0) ? get_message_item(position - 1) : null;
            ChatUI.bindGroupGap(holder.itemView, m2.direction != 0, previous_message != null,
                                (previous_message != null) && (previous_message.direction != 0));
        }
    }

    @Override
    public int getItemCount()
    {
        return ChatUI.size_of(this.messagelistitems);
    }

    public void add_list_clear(List<com.zoffcc.applications.sorm.Message> new_items)
    {
        final long perf_t0 = SystemClock.elapsedRealtime();
        long perf_t = perf_t0;
        // Log.i(TAG, "add_list_clear:" + new_items);

        try
        {
            // Log.i(TAG, "add_list_clear:001:new_items=" + new_items);
            this.messagelistitems.clear();
            this.messagelistitems.addAll(new_items);
            DebugLog.incmsgflow_log(TAG, "friend/adapter.add_list_clear: rows=" + this.messagelistitems.size());
            DebugLog.perf_log(TAG, "friend/adapter:add_list_clear:copy rows=" + this.messagelistitems.size() + " +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
            recompute_all_date_headers();
            DebugLog.perf_log(TAG, "friend/adapter:add_list_clear:date-headers +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
            only_emojis_cache.clear();
            this.notifyDataSetChanged();
            DebugLog.perf_log(TAG, "friend/adapter:add_list_clear:TOTAL rows=" + this.messagelistitems.size() + " +" + (SystemClock.elapsedRealtime() - perf_t0) + "ms");
            // Log.i(TAG, "add_list_clear:002");
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "add_list_clear:EE:" + e.getMessage());
        }
    }

    public boolean add_item(Message new_item)
    {
        // Log.i(TAG, "add_item:" + new_item + ":" + this.messagelistitems.size());

        try
        {
            // A: dedup by DB row id. a live append can race a load/reload that already placed this
            //    same row in the list (e.g. the wait-for-onResume append after a reload); appending
            //    it again would display it twice. the scan is bounded by the load limit and live
            //    appends are infrequent, so it is cheap.
            for (Message existing : this.messagelistitems)
            {
                if (!((existing != null) && (existing.id == new_item.id)))
                {
                    continue;
                }
                DebugLog.incmsgflow_log(TAG, "friend/adapter.add_item: row=" + new_item.id + " DEDUP already-present -> skip");
                return false;

            }

            // HINT: synced messages can arrive out of order (older timestamps). while the chat is open
            //       they are appended at the end; the next full reload re-sorts them. make sure the
            //       resume-skip logic does not hide such an out-of-order append.
            int cnt_old = this.messagelistitems.size();
            if (cnt_old > 0)
            {
                Message prev_last = this.messagelistitems.get(cnt_old - 1);
                if ((prev_last != null) &&
                    ((new_item.sent_timestamp < prev_last.sent_timestamp) ||
                     ((new_item.sent_timestamp == prev_last.sent_timestamp) &&
                      (new_item.sent_timestamp_ms < prev_last.sent_timestamp_ms))))
                {
                    DebugLog.incmsgflow_log(TAG, "friend/adapter.add_item: row=" + new_item.id + " out-of-order ts=" +
                                                  new_item.sent_timestamp + "." + new_item.sent_timestamp_ms + " -> dirty=true");
                    MainActivity.message_list_dirty_while_away = true;
                }
            }

            this.messagelistitems.add(new_item);
            // date header for the appended position (previous positions are unchanged)
            int pos_new = this.messagelistitems.size() - 1;
            String h_new = getDateHeaderText(pos_new);
            String h_prev = (pos_new > 0) ? getDateHeaderText(pos_new - 1) : null;
            date_header_cache.put(pos_new, ((pos_new == 0) || (!h_new.equals(h_prev))) ? h_new : null);
            // TODO: use "notifyItemInserted" !!
            this.notifyDataSetChanged();
            // Log.i(TAG, "add_item:002:" + this.messagelistitems.size());
            DebugLog.incmsgflow_log(TAG, "friend/adapter.add_item: row=" + new_item.id + " appended size=" + this.messagelistitems.size());
            return true;
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "add_item:EE:" + e.getMessage());
        }
        return false;
    }

    synchronized public void redraw_all_items()
    {
        this.notifyDataSetChanged();
    }

    synchronized public boolean update_item(final Message new_item)
    {
        // Log.i(TAG, "update_item:" + new_item);

        boolean found_item = false;

        try
        {
            Iterator it = this.messagelistitems.iterator();
            while (it.hasNext())
            {
                Message m2 = (Message) it.next();

                if (!(m2.id == new_item.id))
                {
                    continue;
                }
                found_item = true;
                int pos = this.messagelistitems.indexOf(m2);
                // Log.i(TAG, "update_item:003:" + pos);
                this.messagelistitems.set(pos, new_item);
                // timestamps may have changed (e.g. read receipt): invalidate this and the next header
                date_header_cache.delete(pos);
                date_header_cache.delete(pos + 1);
                only_emojis_cache.delete(pos);
                this.notifyItemChanged(pos);
                break;

            }

            // this.notifyDataSetChanged();
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "update_item:EE:" + e.getMessage());
        }

        DebugLog.incmsgflow_log(TAG, "friend/adapter.update_item: row=" + new_item.id + " found=" + found_item);
        return found_item;
    }

    /** Draws one message again, nothing in it has changed. */
    synchronized void redraw_item(final long message_db_id)
    {
        for (int pos = 0; pos < this.messagelistitems.size(); pos++)
        {
            if (((Message) this.messagelistitems.get(pos)).id == message_db_id)
            {
                this.notifyItemChanged(pos);
                return;
            }
        }
    }

    synchronized public void remove_item(final Message del_item)
    {
        try
        {
            Iterator it = this.messagelistitems.iterator();
            while (it.hasNext())
            {
                Message m2 = (Message) it.next();

                if (!(m2.id == del_item.id))
                {
                    continue;
                }
                int pos = this.messagelistitems.indexOf(m2);
                this.messagelistitems.remove(pos);
                DebugLog.incmsgflow_log(TAG, "friend/adapter.remove_item: row=" + del_item.id + " pos=" + pos);
                // positions shifted: rebuild the position-keyed caches
                recompute_all_date_headers();
                only_emojis_cache.clear();
                this.notifyItemRemoved(pos);
                break;

            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "update_item:EE:" + e.getMessage());
        }
    }

    @Override
    public CharSequence getSectionText(int position)
    {
        // set fastscroller bluble text
        try
        {
            Message getSectionText_message_object = (Message) messagelistitems.get(position);

            // "load all messages" dummy entry has no meaningful timestamp
            if ((getSectionText_message_object.tox_friendpubkey != null) &&
                (getSectionText_message_object.tox_friendpubkey.equals(TRIFA_SYSTEM_MESSAGE_PEER_PUBKEY)) &&
                (getSectionText_message_object.msg_idv3_hash != null) &&
                (getSectionText_message_object.msg_idv3_hash.equals(MESSAGE_PAGING_LOAD_ALL_HASH)))
            {
                return " ";
            }

            if (getSectionText_message_object.direction == 0)
            {
                // incoming msg
                if (getSectionText_message_object.rcvd_timestamp == getSectionText_message_object_ts)
                {
                    return getSectionText_message_object_ts_string;
                }
                else
                {
                    getSectionText_message_object_ts = getSectionText_message_object.rcvd_timestamp;
                    getSectionText_message_object_ts_string =
                            "  " + only_date_time_format(getSectionText_message_object.rcvd_timestamp) + "          ";
                    return getSectionText_message_object_ts_string;
                }
            }
            else
            {
                // outgoing msg
                if (getSectionText_message_object.sent_timestamp == getSectionText_message_object_ts)
                {
                    return getSectionText_message_object_ts_string;
                }
                else
                {
                    getSectionText_message_object_ts = getSectionText_message_object.sent_timestamp;
                    getSectionText_message_object_ts_string =
                            "  " + only_date_time_format(getSectionText_message_object.sent_timestamp) + "          ";
                    return getSectionText_message_object_ts_string;
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return " ";
        }
    }

    /**
     * Fills the date header cache for the whole list.
     * <p>
     * Making the header text ("Today", "12 Dec 2026") is slow, so it is not
     * made here at all. Rows of the same local day always have the same
     * text, so a row on the same day as the row above gets "no header"
     * (null) right away, with a cheap day number compare.
     * <p>
     * The first row of each day is left out of the cache. Its text is made
     * later by getPrecomputedDateHeader(), only when the row is shown.
     */
    private void recompute_all_date_headers()
    {
        date_header_cache.clear();
        final java.util.TimeZone time_zone = java.util.TimeZone.getDefault();
        long prev_day = 0;
        boolean prev_day_known = false;
        for (int i = 0; i < this.messagelistitems.size(); i++)
        {
            long day = 0;
            boolean day_known = false;
            try
            {
                final long timestamp = messageTimestamp(i);
                // number of the local calendar day (the offset includes summer time)
                day = Math.floorDiv(timestamp + time_zone.getOffset(timestamp), MILLIS_PER_DAY);
                day_known = true;
            }
            catch (Exception e)
            {
                // no day number for this row: it is left out of the cache (text made later)
            }

            if ((i > 0) && (day_known) && (prev_day_known) && (day == prev_day))
            {
                // same day as the row above: same text, so no header here
                date_header_cache.put(i, null);
            }
            prev_day = day;
            prev_day_known = day_known;
        }
    }

    /**
     * Date header to show at this position, or null if none.
     * recompute_all_date_headers() stores "no header" for most rows when the list is (re)loaded;
     * all other positions (first row of a day, invalidated rows) are computed here on demand and remembered.
     */
    public String getPrecomputedDateHeader(int position)
    {
        if ((position < 0) || (position >= this.messagelistitems.size()))
        {
            return null;
        }
        int idx = date_header_cache.indexOfKey(position);
        if (idx >= 0)
        {
            return date_header_cache.valueAt(idx);
        }
        String h = getDateHeaderText(position);
        String prev = (position > 0) ? getDateHeaderText(position - 1) : null;
        String result = ((position == 0) || (!h.equals(prev))) ? h : null;
        date_header_cache.put(position, result);
        return result;
    }

    /**
     * Shows the date above a row of the open chat, when the row is the first
     * one of its day. The caller hides the date first; here it is only shown.
     */
    static void show_date_header_for_row(final int pos, final TextView date_text, final View date_container)
    {
        try
        {
            if ((pos == RecyclerView.NO_POSITION) || (MainActivity.message_list_fragment == null)
                || (MainActivity.message_list_fragment.adapter == null))
            {
                return;
            }
            final String date_header = MainActivity.message_list_fragment.adapter.getPrecomputedDateHeader(pos);
            if (date_header != null)
            {
                date_text.setText(date_header);
                date_container.setVisibility(View.VISIBLE);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Lazy per-position cache for EmojiUtils.isOnlyEmojis() (avoids re-scanning the text on every rebind).
     */
    /**
     * "Only emojis?" test for the text of a row of the open chat, cached by the
     * adapter. Works without an open chat too (then it is not cached).
     */
    static boolean is_only_emojis_for_row(final int pos, final String text)
    {
        try
        {
            if ((pos != RecyclerView.NO_POSITION) && (MainActivity.message_list_fragment != null)
                && (MainActivity.message_list_fragment.adapter != null))
            {
                return MainActivity.message_list_fragment.adapter.is_only_emojis_cached(pos, text);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return com.vanniktech.emoji.EmojiUtils.isOnlyEmojis(text);
    }

    public boolean is_only_emojis_cached(int position, String text)
    {
        return ChatUI.is_only_emojis_cached(only_emojis_cache, position, text);
    }

    public String getDateHeaderText(int position)
    {
        try
        {
            if (position < 0 || position >= messagelistitems.size())
            {
                return "";
            }
            return ChatUI.date(context, messageTimestamp(position));
        }
        catch (Exception e)
        {
            return "";
        }
    }

    long messageTimestamp(int position)
    {
        return ChatUI.messageTimestamp(messagelistitems.get(position));
    }

    public static class DateTime_in_out
    {
        long timestamp;
        int direction;
    }

    public MessagelistAdapter.DateTime_in_out getDateTime(int position)
    {
        MessagelistAdapter.DateTime_in_out ret = new MessagelistAdapter.DateTime_in_out();

        try
        {
            // direction: 0 -> msg received, 1 -> msg sent
            Message getSectionText_message_object2 = (Message) messagelistitems.get(position);

            if (getSectionText_message_object2.direction == 0)
            {
                // incoming msg
                ret.direction = 0;
                if (getSectionText_message_object2.msg_version == 1)
                {
                    ret.timestamp = getSectionText_message_object2.sent_timestamp;
                }
                else
                {
                    ret.timestamp = getSectionText_message_object2.rcvd_timestamp;
                }
                return ret;
            }
            else
            {
                // outgoing msg
                ret.direction = 1;
                if (getSectionText_message_object2.msg_version == 1)
                {
                    ret.timestamp = getSectionText_message_object2.sent_timestamp;
                }
                else
                {
                    ret.timestamp = getSectionText_message_object2.sent_timestamp;
                }
                return ret;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return null;
        }
    }
}
