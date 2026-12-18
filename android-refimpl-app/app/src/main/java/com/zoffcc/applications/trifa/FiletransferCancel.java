package com.zoffcc.applications.trifa;

import android.content.Context;
import android.content.DialogInterface;
import android.util.Log;

import com.zoffcc.applications.sorm.Message;

import androidx.appcompat.app.AlertDialog;
import static com.zoffcc.applications.trifa.HelperFiletransfer.get_filetransfer_filenum_from_id;
import static com.zoffcc.applications.trifa.HelperFiletransfer.set_filetransfer_state_from_id;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperMessage.set_message_state_from_id;
import static com.zoffcc.applications.trifa.MainActivity.tox_file_control;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_CONTROL.TOX_FILE_CONTROL_CANCEL;
import static com.zoffcc.applications.trifa.HelperFiletransfer.remove_vfs_ft_from_cache;
import static com.zoffcc.applications.trifa.HelperMessage.update_single_message_from_messge_id;

/**
 * Cancels (declines) an incoming file transfer of a friend chat, after asking
 * the user. Shared by the file bubbles of waiting incoming files.
 */
final class FiletransferCancel
{
    private static final String TAG = "trifa.FtCancel";

    private FiletransferCancel()
    {
        // only static helpers
    }

    /** Asks "cancel this file transfer?" and cancels it when the user says yes. */
    static void confirm_cancel_incoming(final Context context, final Message message)
    {
        try
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle(context.getString(R.string.MessageListHolder_file_incoming_cancel_ft_title));
            builder.setMessage(context.getString(R.string.MessageListHolder_file_incoming_cancel_ft_message));
            builder.setNegativeButton(context.getString(R.string.MainActivity_no_button), null);
            builder.setPositiveButton(context.getString(R.string.MainActivity_yes_button),
                                      new DialogInterface.OnClickListener()
                                      {
                                          @Override
                                          public void onClick(DialogInterface dialog, int which)
                                          {
                                              cancel_incoming(message);
                                          }
                                      });
            builder.create().show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Tells the friend that the transfer is canceled and marks it as canceled here. */
    static void cancel_incoming(final Message message)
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

            // update message view (switches to the "canceled" holder)
            update_single_message_from_messge_id(message.id, true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
