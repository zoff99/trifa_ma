package com.zoffcc.applications.trifa;

import android.content.Context;
import android.content.DialogInterface;
import android.util.Log;
import android.view.View;

import com.zoffcc.applications.sorm.Message;

import androidx.appcompat.app.AlertDialog;
import static com.zoffcc.applications.trifa.HelperFiletransfer.get_filetransfer_filenum_from_id;
import static com.zoffcc.applications.trifa.HelperFiletransfer.set_filetransfer_state_from_id;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperMessage.set_message_state_from_id;
import static com.zoffcc.applications.trifa.MainActivity.tox_file_control;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_CONTROL.TOX_FILE_CONTROL_CANCEL;
import static com.zoffcc.applications.trifa.HelperFiletransfer.remove_ft_from_cache;
import static com.zoffcc.applications.trifa.HelperFiletransfer.remove_vfs_ft_from_cache;
import static com.zoffcc.applications.trifa.HelperMessage.set_message_queueing_from_id;
import static com.zoffcc.applications.trifa.HelperMessage.update_single_message_from_messge_id;

/**
 * Cancels a file transfer of a friend chat, after asking the user.
 * Shared by all file bubbles that have a cancel button.
 * <p>
 * Every cancel does the same steps: tell the friend, mark the transfer and
 * the message as canceled, forget cached data, hide the given views and
 * redraw the message (it then shows the "canceled" bubble).
 */
final class FiletransferCancel
{
    private static final String TAG = "trifa.FtCancel";

    private FiletransferCancel()
    {
        // only static helpers
    }

    /** Asks before canceling an incoming transfer. */
    static void confirm_cancel_incoming(final Context context, final Message message, final View... views_to_hide)
    {
        confirm(context, R.string.MessageListHolder_file_incoming_cancel_ft_title,
                R.string.MessageListHolder_file_incoming_cancel_ft_message, new Runnable()
                {
                    @Override
                    public void run()
                    {
                        cancel_incoming(message, views_to_hide);
                    }
                });
    }

    /** Asks before canceling an outgoing transfer that is offered or running. */
    static void confirm_cancel_outgoing(final Context context, final Message message, final View... views_to_hide)
    {
        confirm(context, R.string.MessageListHolder_file_outgoing_cancel_ft_title,
                R.string.MessageListHolder_file_outgoing_cancel_ft_message, new Runnable()
                {
                    @Override
                    public void run()
                    {
                        cancel_outgoing(message, views_to_hide);
                    }
                });
    }

    /** Asks before canceling an outgoing transfer that has not started yet (it may still be queued). */
    static void confirm_cancel_outgoing_not_started(final Context context, final Message message)
    {
        confirm(context, R.string.MessageListHolder_file_outgoing_cancel_ft_title,
                R.string.MessageListHolder_file_outgoing_cancel_ft_message, new Runnable()
                {
                    @Override
                    public void run()
                    {
                        cancel_outgoing_not_started(message);
                    }
                });
    }

    /** Shows the yes/no dialog and runs on_yes when the user says yes. */
    private static void confirm(final Context context, final int title_res, final int message_res, final Runnable on_yes)
    {
        try
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle(context.getString(title_res));
            builder.setMessage(context.getString(message_res));
            builder.setNegativeButton(context.getString(R.string.MainActivity_no_button), null);
            builder.setPositiveButton(context.getString(R.string.MainActivity_yes_button),
                                      new DialogInterface.OnClickListener()
                                      {
                                          @Override
                                          public void onClick(DialogInterface dialog, int which)
                                          {
                                              on_yes.run();
                                          }
                                      });
            builder.create().show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Cancels an incoming transfer. */
    static void cancel_incoming(final Message message, final View... views_to_hide)
    {
        try
        {
            Log.i(TAG, "cancel_incoming");
            tox_file_control(tox_friend_by_public_key__wrapper(message.tox_friendpubkey),
                             get_filetransfer_filenum_from_id(message.filetransfer_id),
                             TOX_FILE_CONTROL_CANCEL.value);
            set_filetransfer_state_from_id(message.filetransfer_id, TOX_FILE_CONTROL_CANCEL.value);
            set_message_state_from_id(message.id, TOX_FILE_CONTROL_CANCEL.value);

            remove_vfs_ft_from_cache(message);

            hide(views_to_hide);
            // update message view (switches to the "canceled" holder)
            update_single_message_from_messge_id(message.id, true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Cancels an outgoing transfer that is offered or running. */
    static void cancel_outgoing(final Message message, final View... views_to_hide)
    {
        try
        {
            // FLOW file-out | out | ui | cancel button -> native tox_file_control
            int res = tox_file_control(tox_friend_by_public_key__wrapper(message.tox_friendpubkey),
                                       get_filetransfer_filenum_from_id(message.filetransfer_id),
                                       TOX_FILE_CONTROL_CANCEL.value);
            Log.i(TAG, "cancel_outgoing:res=" + res);
            set_filetransfer_state_from_id(message.filetransfer_id, TOX_FILE_CONTROL_CANCEL.value);
            set_message_state_from_id(message.id, TOX_FILE_CONTROL_CANCEL.value);

            // TODO: cleanup duplicated outgoing files from provider here ************
            remove_ft_from_cache(message);

            hide(views_to_hide);
            // update message view
            update_single_message_from_messge_id(message.id, true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "cancel_outgoing:EE:" + e.getMessage());
        }
    }

    /**
     * Cancels an outgoing transfer that has not started yet. A transfer that
     * still waits in the queue is only taken out of the queue; the friend was
     * never told about it.
     */
    static void cancel_outgoing_not_started(final Message message)
    {
        try
        {
            set_filetransfer_state_from_id(message.filetransfer_id, TOX_FILE_CONTROL_CANCEL.value);
            if (message.ft_outgoing_queued)
            {
                set_message_queueing_from_id(message.id, false);
            }
            else
            {
                int res = tox_file_control(tox_friend_by_public_key__wrapper(message.tox_friendpubkey),
                                           get_filetransfer_filenum_from_id(message.filetransfer_id),
                                           TOX_FILE_CONTROL_CANCEL.value);
                Log.i(TAG, "cancel_outgoing_not_started:res=" + res);
            }

            set_message_state_from_id(message.id, TOX_FILE_CONTROL_CANCEL.value);

            // TODO: cleanup duplicated outgoing files from provider here ************
            remove_ft_from_cache(message);

            // update message view
            update_single_message_from_messge_id(message.id, true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "cancel_outgoing_not_started:EE:" + e.getMessage());
        }
    }

    /** Hides the views of the bubble that make no sense after the cancel (button, progress bar). */
    private static void hide(final View... views)
    {
        if (views == null)
        {
            return;
        }
        for (View view : views)
        {
            if (view != null)
            {
                view.setVisibility(View.GONE);
            }
        }
    }
}
