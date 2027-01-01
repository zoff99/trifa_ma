package com.zoffcc.applications.trifa;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.zoffcc.applications.sorm.Message;

import static com.zoffcc.applications.trifa.HelperFriend.get_friend_name_from_pubkey;
import static com.zoffcc.applications.trifa.UiFormat.long_date_time_format_or_empty;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_FILE;

/**
 * The sheet that opens when you tap a message, and the Info sheet.
 *
 * Text message: emoji reactions (only if the friend can use them), Reply, Edit (only own messages), Copy, Select, Info, Delete.
 * File message: Export, Share, Select, Info, Delete.
 *
 * Export, Share and Delete reuse the select action bar: the message is
 * selected first and then the matching action bar button is run.
 */
public class ChatMessageSheet
{
    private static final String TAG = "trifa.ChatMessageSheet";

    private ChatMessageSheet()
    {
    }

    /** Opens the action sheet for one message. */
    static void show(final Context context, final View row_view, final Message message)
    {
        try
        {
            final boolean is_file = (message.TRIFA_MESSAGE_TYPE == TRIFA_MSG_FILE.value);
            final BottomSheetDialog dialog = new BottomSheetDialog(context);
            final View content = LayoutInflater.from(context).inflate(R.layout.chat_message_sheet, null);
            final LinearLayout rows = content.findViewById(R.id.chat_sheet_rows);

            fill_preview(context, content, message, is_file);

            if (is_file)
            {
                add_action(context, dialog, rows, R.drawable.chat_ic_export, R.string.chat_sheet_export, false,
                           new Runnable()
                           {
                               @Override
                               public void run()
                               {
                                   select_and_run(context, row_view, message, R.id.action_save);
                               }
                           });
                add_action(context, dialog, rows, R.drawable.chat_ic_share, R.string.chat_sheet_share, false,
                           new Runnable()
                           {
                               @Override
                               public void run()
                               {
                                   select_and_run(context, row_view, message, R.id.action_share);
                               }
                           });
            }
            else
            {
                ReactionSheetRow.add(context, dialog, rows, message);
                add_action(context, dialog, rows, R.drawable.chat_ic_reply, R.string.chat_sheet_reply, false,
                           new Runnable()
                           {
                               @Override
                               public void run()
                               {
                                   MessageListActivity.add_quote_message_text(message.text);
                               }
                           });
                if (HelperMessageEdit.can_edit_message(message.id))
                {
                    add_action(context, dialog, rows, R.drawable.chat_ic_edit, R.string.chat_sheet_edit, false,
                               new Runnable()
                               {
                                   @Override
                                   public void run()
                                   {
                                       MainActivity.message_list_activity.composer_edit.start(message);
                                   }
                               });
                }
                add_action(context, dialog, rows, R.drawable.chat_ic_copy, R.string.chat_sheet_copy, false,
                           new Runnable()
                           {
                               @Override
                               public void run()
                               {
                                   copy_text(context, message.text);
                               }
                           });
            }
            add_action(context, dialog, rows, R.drawable.chat_ic_select, R.string.chat_sheet_select, false,
                       new Runnable()
                       {
                           @Override
                           public void run()
                           {
                               MessageListActivity.onLongClick_message_helper(context, row_view, false, message);
                           }
                       });
            add_action(context, dialog, rows, R.drawable.chat_ic_info, R.string.chat_sheet_info, false,
                       new Runnable()
                       {
                           @Override
                           public void run()
                           {
                               show_info(context, message);
                           }
                       });
            add_action(context, dialog, rows, R.drawable.chat_ic_delete, R.string.chat_sheet_delete, true,
                       new Runnable()
                       {
                           @Override
                           public void run()
                           {
                               select_and_run(context, row_view, message, R.id.action_delete);
                           }
                       });

            dialog.setContentView(content);
            dialog.show();
            make_sheet_background_transparent(content);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Opens the Info sheet for one message. */
    static void show_info(final Context context, final Message message)
    {
        try
        {
            final boolean is_file = (message.TRIFA_MESSAGE_TYPE == TRIFA_MSG_FILE.value);
            final boolean outgoing = (message.direction != 0);
            final BottomSheetDialog dialog = new BottomSheetDialog(context);
            final View content = LayoutInflater.from(context).inflate(R.layout.chat_message_sheet, null);
            fill_info_sheet_rows(context, message, is_file, outgoing, dialog, content);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of show_info(): fills the rows of the message info sheet. */
    private static void fill_info_sheet_rows(final Context context, final Message message, final boolean is_file, final boolean outgoing, final BottomSheetDialog dialog, final View content) throws Exception
    {
        final LinearLayout rows = content.findViewById(R.id.chat_sheet_rows);

        fill_preview(context, content, message, is_file);
        // the Info sheet always shows the whole file name or text, never cut
        final TextView preview_title = content.findViewById(R.id.chat_sheet_preview_title);
        preview_title.setMaxLines(Integer.MAX_VALUE);
        preview_title.setEllipsize(null);
        // the name can be selected and copied (long press on it)
        preview_title.setTextIsSelectable(true);
        if (outgoing)
        {
            final String time = ChatUI.time(context, ChatUI.messageTimestamp(message));
            ((TextView) content.findViewById(R.id.chat_sheet_preview_meta)).setText(
                    context.getString(R.string.chat_info_your_message) + " \u2022 " + time);
        }

        final long timestamp = ChatUI.messageTimestamp(message);
        add_info_row(context, rows, outgoing ? R.string.chat_info_sent : R.string.chat_info_received,
                     long_date_time_format_or_empty(timestamp));
        final MessageInfoEdits edits = new MessageInfoEdits(context, rows, message);
        edits.add_time_row();

        if (outgoing && !is_file)
        {
            final int status;
            final int via;
            if (message.read)
            {
                status = R.string.chat_read;
                via = R.string.chat_info_via_direct;
            }
            else if (message.msg_at_relay)
            {
                status = R.string.chat_relayed;
                via = R.string.chat_info_via_relay;
            }
            else if (message.sent_push > 0)
            {
                status = R.string.chat_push_requested;
                via = R.string.chat_info_via_push;
            }
            else
            {
                status = R.string.chat_pending;
                via = R.string.chat_info_via_none;
            }
            add_info_row(context, rows, R.string.chat_info_status, context.getString(status));
            add_info_row(context, rows, R.string.chat_info_via, context.getString(via));
        }

        if (is_file)
        {
            final String filename = ChatFtOutgoingCard.filename_of(context, message.filename_fullpath,
                                                                   message.storage_frame_work,
                                                                   message.filetransfer_id);
            final String mime = ChatFtOutgoingCard.mime_of(context, message.filename_fullpath,
                                                           message.storage_frame_work, filename);
            add_info_row(context, rows, R.string.chat_info_type,
                         context.getString(R.string.chat_info_type_file, ChatUI.ftTypeLabel(mime, filename)));
            // size for every file kind (images and audio included)
            add_info_row(context, rows, R.string.chat_info_size,
                         ChatUI.ftSize(ChatFtOutgoingCard.filesize_of_message(context, message)));
        }
        else
        {
            final int length = (message.text != null) ? message.text.length() : 0;
            add_info_row(context, rows, R.string.chat_info_type,
                         context.getString(R.string.chat_info_type_text, length));
        }

        MessageInfoReactions.add(context, rows, message);
        edits.add_earlier_versions();

        // all internal fields of the message, closed until "Details" is tapped
        MessageInfoDetails.add(context, dialog, rows, MessageInfoDetails.for_message(context, message));

        // with the details open the sheet can be taller than the screen, so it scrolls
        final View sheet_view = MessageInfoDetails.scrollable(context, content);
        dialog.setContentView(sheet_view);
        dialog.show();
        make_sheet_background_transparent(sheet_view);
    }

    // ------------------------------------------------------------------
    // group chat versions
    // ------------------------------------------------------------------

    /** Sender of a group message as "Name <middle dot> abc123" (names can be the same), or "You". */
    private static String group_who(Context context, com.zoffcc.applications.sorm.GroupMessage m)
    {
        if (m.direction != 0)
        {
            return context.getString(R.string.chat_you);
        }
        final String name = (m.tox_group_peername != null) ? m.tox_group_peername : "";
        return name + " \u00B7 " + ChatUI.shortPeerId(m.tox_group_peer_pubkey);
    }

    private static long group_file_size(Context context, com.zoffcc.applications.sorm.GroupMessage m)
    {
        if (m.filesize > 0)
        {
            return m.filesize;
        }
        return ChatFtOutgoingCard.filesize_of_message(context, ChatTabPanel.message_from_group(m));
    }

    private static void fill_group_preview(Context context, View content, com.zoffcc.applications.sorm.GroupMessage m,
                                           boolean is_file)
    {
        String title = m.text;
        final String time = ChatUI.time(context, m.sent_timestamp);
        String meta = group_who(context, m) + " \u00B7 " + time;
        if (is_file)
        {
            title = ChatFtOutgoingCard.filename_of(context, m.filename_fullpath, m.storage_frame_work, -1);
            meta = group_who(context, m) + " \u00B7 " + ChatUI.ftSize(group_file_size(context, m)) + " \u00B7 " + time;
        }
        ((TextView) content.findViewById(R.id.chat_sheet_preview_title)).setText(title);
        ((TextView) content.findViewById(R.id.chat_sheet_preview_meta)).setText(meta);
    }

    /** Selects the group message in the select bar, then runs one select bar button. */
    private static void group_select_and_run(Context context, View row_view,
                                             com.zoffcc.applications.sorm.GroupMessage message, int action_id)
    {
        GroupMessageListActivity.onLongClick_message_helper(context, row_view, false, message);
        GroupMessageListActivity.run_action_mode_item(action_id);
    }

    /** Opens the action sheet for one group message (same actions as in the friend chat). */
    static void show_group(final Context context, final View row_view, final com.zoffcc.applications.sorm.GroupMessage message)
    {
        try
        {
            final boolean is_file = (message.TRIFA_MESSAGE_TYPE == TRIFA_MSG_FILE.value);
            final BottomSheetDialog dialog = new BottomSheetDialog(context);
            final View content = LayoutInflater.from(context).inflate(R.layout.chat_message_sheet, null);
            final LinearLayout rows = content.findViewById(R.id.chat_sheet_rows);
            fill_group_preview(context, content, message, is_file);

            if (is_file)
            {
                add_action(context, dialog, rows, R.drawable.chat_ic_export, R.string.chat_sheet_export, false,
                           new Runnable()
                           {
                               @Override
                               public void run()
                               {
                                   group_select_and_run(context, row_view, message, R.id.action_save);
                               }
                           });
                add_action(context, dialog, rows, R.drawable.chat_ic_share, R.string.chat_sheet_share, false,
                           new Runnable()
                           {
                               @Override
                               public void run()
                               {
                                   group_select_and_run(context, row_view, message, R.id.action_share);
                               }
                           });
            }
            else
            {
                add_action(context, dialog, rows, R.drawable.chat_ic_reply, R.string.chat_sheet_reply, false,
                           new Runnable()
                           {
                               @Override
                               public void run()
                               {
                                   GroupMessageListActivity.add_quote_group_message_text(message.text);
                               }
                           });
                add_action(context, dialog, rows, R.drawable.chat_ic_copy, R.string.chat_sheet_copy, false,
                           new Runnable()
                           {
                               @Override
                               public void run()
                               {
                                   copy_text(context, message.text);
                               }
                           });
            }
            add_action(context, dialog, rows, R.drawable.chat_ic_select, R.string.chat_sheet_select, false,
                       new Runnable()
                       {
                           @Override
                           public void run()
                           {
                               GroupMessageListActivity.onLongClick_message_helper(context, row_view, false, message);
                           }
                       });
            // only for messages from other peers: open the info screen of the sender
            if (message.direction == 0)
            {
                add_action(context, dialog, rows, R.drawable.chat_ic_person, R.string.chat_sheet_peer_info, false,
                           new Runnable()
                           {
                               @Override
                               public void run()
                               {
                                   ChatUI.openGroupPeerInfo(context, message.group_identifier,
                                                            message.tox_group_peer_pubkey);
                               }
                           });
            }
            add_action(context, dialog, rows, R.drawable.chat_ic_info, R.string.chat_sheet_info, false,
                       new Runnable()
                       {
                           @Override
                           public void run()
                           {
                               show_group_info(context, message);
                           }
                       });
            add_action(context, dialog, rows, R.drawable.chat_ic_delete, R.string.chat_sheet_delete, true,
                       new Runnable()
                       {
                           @Override
                           public void run()
                           {
                               group_select_and_run(context, row_view, message, R.id.action_delete);
                           }
                       });

            dialog.setContentView(content);
            dialog.show();
            make_sheet_background_transparent(content);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Info sheet for one group message. */
    static void show_group_info(final Context context, final com.zoffcc.applications.sorm.GroupMessage message)
    {
        try
        {
            final boolean is_file = (message.TRIFA_MESSAGE_TYPE == TRIFA_MSG_FILE.value);
            final boolean outgoing = (message.direction != 0);
            final BottomSheetDialog dialog = new BottomSheetDialog(context);
            fill_group_info_sheet_rows(context, message, is_file, outgoing, dialog);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of show_group_info(): fills the rows of the group message info sheet. */
    private static void fill_group_info_sheet_rows(final Context context, final com.zoffcc.applications.sorm.GroupMessage message, final boolean is_file, final boolean outgoing, final BottomSheetDialog dialog) throws Exception
    {
        final View content = LayoutInflater.from(context).inflate(R.layout.chat_message_sheet, null);
        final LinearLayout rows = content.findViewById(R.id.chat_sheet_rows);

        fill_group_preview(context, content, message, is_file);
        // the Info sheet always shows the whole file name or text, never cut
        final TextView preview_title = content.findViewById(R.id.chat_sheet_preview_title);
        preview_title.setMaxLines(Integer.MAX_VALUE);
        preview_title.setEllipsize(null);
        // the name can be selected and copied (long press on it)
        preview_title.setTextIsSelectable(true);

        add_info_row(context, rows, outgoing ? R.string.chat_info_sent : R.string.chat_info_received,
                     long_date_time_format_or_empty(message.sent_timestamp));
        if (!outgoing)
        {
            add_person_card(context, dialog, rows, R.string.chat_info_from, message.tox_group_peername,
                            message.group_identifier, message.tox_group_peer_pubkey);
            // how the message came: directly, or synced through other peers
            final String via;
            if (message.was_synced)
            {
                via = (message.sync_confirmations > 0) ?
                      context.getString(R.string.chat_info_via_synced, message.sync_confirmations) :
                      context.getString(R.string.chat_info_via_synced_unknown);
            }
            else
            {
                via = context.getString(R.string.chat_info_via_direct);
            }
            add_info_row(context, rows, R.string.chat_info_via, via);
        }
        if (message.private_message == 1)
        {
            final String peer = outgoing ? message.sent_privately_to_tox_group_peer_pubkey :
                                message.tox_group_peer_pubkey;
            String name = null;
            try
            {
                name = HelperGroup.tox_group_peer_get_name__wrapper(message.group_identifier, peer);
            }
            catch (Exception ignored)
            {
            }
            if ((name == null) || name.equals("-1"))
            {
                name = (message.tox_group_peername != null) ? message.tox_group_peername : "";
            }
            if (outgoing)
            {
                add_person_card(context, dialog, rows, R.string.chat_info_private, name,
                                message.group_identifier, peer);
            }
            else
            {
                add_info_row(context, rows, R.string.chat_info_private,
                             context.getString(R.string.chat_info_private_to_you));
            }
        }
        if (is_file)
        {
            final String filename = ChatFtOutgoingCard.filename_of(context, message.filename_fullpath,
                                                                   message.storage_frame_work, -1);
            final String mime = ChatFtOutgoingCard.mime_of(context, message.filename_fullpath,
                                                           message.storage_frame_work, filename);
            add_info_row(context, rows, R.string.chat_info_type,
                         context.getString(R.string.chat_info_type_file, ChatUI.ftTypeLabel(mime, filename)));
            add_info_row(context, rows, R.string.chat_info_size, ChatUI.ftSize(group_file_size(context, message)));
        }
        else
        {
            final int length = (message.text != null) ? message.text.length() : 0;
            add_info_row(context, rows, R.string.chat_info_type,
                         context.getString(R.string.chat_info_type_text, length));
        }

        // all internal fields of the message, closed until "Details" is tapped
        MessageInfoDetails.add(context, dialog, rows, MessageInfoDetails.for_group_message(context, message));

        // with the details open the sheet can be taller than the screen, so it scrolls
        final View sheet_view = MessageInfoDetails.scrollable(context, content);
        dialog.setContentView(sheet_view);
        dialog.show();
        make_sheet_background_transparent(sheet_view);
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    /** Preview card at the top: message text or file name, plus who and when. */
    private static void fill_preview(Context context, View content, Message message, boolean is_file)
    {
        String title = message.text;
        String meta;
        final String who = (message.direction != 0) ? context.getString(R.string.chat_you) :
                           get_friend_name_from_pubkey(message.tox_friendpubkey);
        final String time = ChatUI.time(context, ChatUI.messageTimestamp(message));
        if (is_file)
        {
            title = ChatFtOutgoingCard.filename_of(context, message.filename_fullpath, message.storage_frame_work,
                                                   message.filetransfer_id);
            final long size = ChatFtOutgoingCard.filesize_of_message(context, message);
            meta = who + " \u2022 " + ChatUI.ftSize(size) + " \u2022 " + time;
        }
        else
        {
            meta = who + " \u2022 " + time;
        }
        ((TextView) content.findViewById(R.id.chat_sheet_preview_title)).setText(title);
        ((TextView) content.findViewById(R.id.chat_sheet_preview_meta)).setText(meta);
    }

    /** Adds one tappable action row. The dialog closes, then the action runs. Used by TrifaSheet too. */
    static void add_action(Context context, final BottomSheetDialog dialog, LinearLayout rows, int icon,
                           int label, boolean is_delete, final Runnable action)
    {
        add_action(context, dialog, rows, icon, context.getString(label), is_delete, action);
    }

    /** Same as above, with a label text that is already made (for example a file name). */
    static void add_action(Context context, final BottomSheetDialog dialog, LinearLayout rows, int icon,
                           String label, boolean is_delete, final Runnable action)
    {
        final View row = LayoutInflater.from(context).inflate(R.layout.chat_sheet_action, rows, false);
        final int color = ChatUI.color(context, is_delete ? R.color.chat_ft_cancel : R.color.chat_accent_text);
        final ImageView icon_view = row.findViewById(R.id.chat_sheet_action_icon);
        icon_view.setImageResource(icon);
        icon_view.setImageTintList(android.content.res.ColorStateList.valueOf(color));
        final TextView text_view = row.findViewById(R.id.chat_sheet_action_text);
        text_view.setText(label);
        text_view.setTextColor(is_delete ? color : ChatUI.textColor(context));
        row.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                dialog.dismiss();
                try
                {
                    action.run();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
        rows.addView(row);
    }

    static void add_info_row(Context context, LinearLayout rows, int label, String value)
    {
        add_info_row(context, rows, context.getString(label), value);
    }

    /** One "label ... value" row of an info sheet. Used by TrifaSheet too. */
    static void add_info_row(Context context, LinearLayout rows, String label, CharSequence value)
    {
        final View row = LayoutInflater.from(context).inflate(R.layout.chat_sheet_info_row, rows, false);
        ((TextView) row.findViewById(R.id.chat_info_label)).setText(label);
        ((TextView) row.findViewById(R.id.chat_info_value)).setText(value);
        rows.addView(row);
    }

    /** A label and a card with one person of a group. A tap opens the info screen of this person. */
    private static void add_person_card(final Context context, final BottomSheetDialog dialog, final LinearLayout rows,
                                        final int label, final String name, final String group_id,
                                        final String peer_pubkey)
    {
        final View person = LayoutInflater.from(context).inflate(R.layout.chat_sheet_person, rows, false);
        ((TextView) person.findViewById(R.id.chat_person_label)).setText(label);
        ((TextView) person.findViewById(R.id.chat_person_name)).setText(name);
        ((TextView) person.findViewById(R.id.chat_person_id)).setText(ChatUI.shortPeerId(peer_pubkey));
        // same color as the name in the chat
        final int peer_color = ChatUI.senderColor(context, peer_pubkey);
        final ImageView icon = person.findViewById(R.id.chat_person_icon);
        icon.setImageTintList(android.content.res.ColorStateList.valueOf(peer_color));

        person.findViewById(R.id.chat_person_card).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    dialog.dismiss();
                    ChatUI.openGroupPeerInfo(context, group_id, peer_pubkey);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
        rows.addView(person);
    }

    /** Selects the message in the action bar, then runs one action bar button. */
    private static void select_and_run(Context context, View row_view, Message message, int action_id)
    {
        MessageListActivity.onLongClick_message_helper(context, row_view, false, message);
        MessageListActivity.run_action_mode_item(action_id);
    }

    static void copy_text(Context context, String text)
    {
        try
        {
            final ClipboardManager clipboard = (ClipboardManager) context.getSystemService(
                    Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("message", text));
            Toast.makeText(context, R.string.chat_sheet_copied, Toast.LENGTH_SHORT).show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * The sheet draws its own round corners and colors (light and dark).
     * The Material bottom sheet frame paints a white background of its own
     * when it is laid out, so before every draw the frame is made
     * transparent again (only if it got a background).
     */
    static void make_sheet_background_transparent(final View content)
    {
        try
        {
            content.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener()
            {
                @Override
                public boolean onPreDraw()
                {
                    try
                    {
                        final ViewGroup parent = (ViewGroup) content.getParent();
                        if ((parent != null) && (parent.getBackground() != null))
                        {
                            parent.setBackground(null);
                        }
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                    return true;
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
