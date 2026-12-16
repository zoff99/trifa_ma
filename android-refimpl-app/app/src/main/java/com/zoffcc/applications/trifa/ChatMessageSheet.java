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
import static com.zoffcc.applications.trifa.HelperGeneric.long_date_time_format_or_empty;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_FILE;

/**
 * The sheet that opens when you tap a message, and the Info sheet.
 *
 * Text message: Reply, Copy, Select, Info, Delete.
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
                add_action(context, dialog, rows, R.drawable.chat_ic_reply, R.string.chat_sheet_reply, false,
                           new Runnable()
                           {
                               @Override
                               public void run()
                               {
                                   MessageListActivity.add_quote_message_text(message.text);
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
                ((TextView) content.findViewById(R.id.chat_sheet_preview_meta)).setText(
                        R.string.chat_info_your_message);
            }

            final long timestamp = ChatUI.messageTimestamp(message);
            add_info_row(context, rows, outgoing ? R.string.chat_info_sent : R.string.chat_info_received,
                         long_date_time_format_or_empty(timestamp));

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

            dialog.setContentView(content);
            dialog.show();
            make_sheet_background_transparent(content);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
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
            meta = who + " • " + ChatUI.ftSize(size) + " • " + time;
        }
        else
        {
            meta = who + " • " + time;
        }
        ((TextView) content.findViewById(R.id.chat_sheet_preview_title)).setText(title);
        ((TextView) content.findViewById(R.id.chat_sheet_preview_meta)).setText(meta);
    }

    /** Adds one tappable action row. The dialog closes, then the action runs. */
    private static void add_action(Context context, final BottomSheetDialog dialog, LinearLayout rows, int icon,
                                   int label, boolean is_delete, final Runnable action)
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

    private static void add_info_row(Context context, LinearLayout rows, int label, String value)
    {
        final View row = LayoutInflater.from(context).inflate(R.layout.chat_sheet_info_row, rows, false);
        ((TextView) row.findViewById(R.id.chat_info_label)).setText(label);
        ((TextView) row.findViewById(R.id.chat_info_value)).setText(value);
        rows.addView(row);
    }

    /** Selects the message in the action bar, then runs one action bar button. */
    private static void select_and_run(Context context, View row_view, Message message, int action_id)
    {
        MessageListActivity.onLongClick_message_helper(context, row_view, false, message);
        MessageListActivity.run_action_mode_item(action_id);
    }

    private static void copy_text(Context context, String text)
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
    private static void make_sheet_background_transparent(final View content)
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
