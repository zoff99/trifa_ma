package com.zoffcc.applications.trifa;

import android.view.View;
import com.zoffcc.applications.sorm.GroupMessage;
import androidx.recyclerview.widget.RecyclerView;
import static com.zoffcc.applications.trifa.HelperGeneric.string_is_in_list;
import static com.zoffcc.applications.trifa.HelperGeneric.bytesToHex;
import static com.zoffcc.applications.trifa.MainActivity.PREF__toxirc_muted_peers;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOXIRC_NGC_PUBKEY;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOXIRC_TOKTOK_GROUPID;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOXIRC_TOKTOK_IRC_USER_PUBKEY;

/**
 * Sender names in group chats, shared by the group text and file bubbles:
 * the real sender of messages that come through the toxirc bridge, and when
 * the sender name is shown above a row.
 */
final class GroupToxircNames
{
    private static final int IRC_TEXT_LEN_MIN = 3;

    private GroupToxircNames()
    {
        // only static helpers
    }

    /** The real sender of a message. "changed" is false when nothing had to be corrected. */
    static final class CorrectedSender
    {
        boolean changed;
        String tox_peername;
        String text;
        String tox_peerpubkey;
    }

    /**
     * Shows the sender name above a group message row when the sender is not
     * the same as in the row before (or for the very first row). The caller
     * hides the name first; here it is only shown.
     */
    static void show_peer_name_if_sender_changed(final int my_position, final View peer_name_text)
    {
        if (my_position != RecyclerView.NO_POSITION)
        {
            try
            {
                if (MainActivity.group_message_list_fragment.adapter != null)
                {
                    if (my_position < 1)
                    {
                        peer_name_text.setVisibility(View.VISIBLE);
                    }
                    else
                    {
                        CorrectedSender res2 = correct_pubkey(
                                MainActivity.group_message_list_fragment.adapter.get_item(my_position));

                        CorrectedSender res3 = correct_pubkey(
                                MainActivity.group_message_list_fragment.adapter.get_item(my_position - 1));

                        String peer_cur = null;
                        String peer_prev = null;

                        if (res2.changed)
                        {
                            peer_cur = res2.tox_peerpubkey;
                        }
                        else
                        {
                            peer_cur = MainActivity.group_message_list_fragment.adapter.get_item(
                                    my_position).tox_group_peer_pubkey;
                        }

                        if (res3.changed)
                        {
                            peer_prev = res3.tox_peerpubkey;
                        }
                        else
                        {
                            peer_prev = MainActivity.group_message_list_fragment.adapter.get_item(
                                    my_position - 1).tox_group_peer_pubkey;
                        }

                        if ((peer_cur == null) || (peer_prev == null))
                        {
                            peer_name_text.setVisibility(View.VISIBLE);
                        }
                        else if (!peer_cur.equals(peer_prev))
                        {
                            peer_name_text.setVisibility(View.VISIBLE);
                        }
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }

    /**
     * Messages of the toxirc bridge all come from one peer and start with
     * "&lt;name&gt; ". This finds the real sender name, cuts it off the text and
     * makes a stable fake public key for that name (for the color and avatar).
     * For every other message "changed" stays false.
     */
    static CorrectedSender correct_pubkey(final GroupMessage m)
    {
        CorrectedSender ret = new CorrectedSender();
        ret.changed = false;

        try
        {
            if (m.group_identifier.equals(TOXIRC_TOKTOK_GROUPID))
            {
                correct_irc_pubkey(m, ret);

                try
                {
                    if (ret.tox_peerpubkey.equals(TOXIRC_TOKTOK_IRC_USER_PUBKEY) && ret.changed)
                    {
                        // toktok irc messages will be displayed in a special way
                        if (ret.text.length() > (IRC_TEXT_LEN_MIN + 1))
                        {
                            if (ret.text.startsWith("<"))
                            {
                                int start_pos = ret.text.indexOf("<");
                                int end_pos = ret.text.indexOf("> ");

                                if ((start_pos > -1) && (end_pos > -1) && (end_pos > start_pos))
                                {
                                    try
                                    {
                                        String peer_name_corrected = ret.text.substring(start_pos + 1, end_pos);

                                        ret.tox_peername = peer_name_corrected;

                                        if (string_is_in_list(peer_name_corrected, PREF__toxirc_muted_peers))
                                        {
                                            ret.text = "** muted **";
                                        }
                                        else
                                        {
                                            ret.text = ret.text.substring(end_pos + 2);
                                        }

                                        String new_fake_pubkey = bytesToHex(TrifaSetPatternActivity.sha256(
                                                TrifaSetPatternActivity.StringToBytes2(
                                                        ret.tox_peerpubkey + "--" + peer_name_corrected)));

                                        new_fake_pubkey = new_fake_pubkey.substring(1, new_fake_pubkey.length() - 2);
                                        ret.tox_peerpubkey = new_fake_pubkey;
                                        ret.changed = true;
                                    }
                                    catch (Exception e)
                                    {
                                        e.printStackTrace();
                                    }
                                }
                            }
                        }
                    }
                }
                catch (Exception ignored)
                {
                }
            }
        }
        catch (Exception ignored)
        {
        }
        return ret;
    }

    /** Part of correct_pubkey(): works out the real sender of a toxirc message. */
    private static void correct_irc_pubkey(final GroupMessage m, final CorrectedSender ret) throws Exception
    {
        try
        {
            if (m.tox_group_peer_pubkey.equals(TOXIRC_NGC_PUBKEY))
            {
                // toxirc messages will be displayed in a special way
                if (m.text.length() > (IRC_TEXT_LEN_MIN + 1))
                {
                    if (m.text.startsWith("<"))
                    {
                        int start_pos = m.text.indexOf("<");
                        int end_pos = m.text.indexOf("> ");

                        if ((start_pos > -1) && (end_pos > -1) && (end_pos > start_pos))
                        {
                            try
                            {
                                String peer_name_corrected = m.text.substring(start_pos + 1, end_pos);

                                ret.tox_peername = peer_name_corrected;

                                if (string_is_in_list(peer_name_corrected, PREF__toxirc_muted_peers))
                                {
                                    ret.text = "** muted **";
                                }
                                else
                                {
                                    ret.text = m.text.substring(end_pos + 2);
                                }

                                String new_fake_pubkey = bytesToHex(TrifaSetPatternActivity.sha256(
                                        TrifaSetPatternActivity.StringToBytes2(
                                                m.tox_group_peer_pubkey + "--" + peer_name_corrected)));

                                new_fake_pubkey = new_fake_pubkey.substring(1, new_fake_pubkey.length() - 2);
                                ret.tox_peerpubkey = new_fake_pubkey;
                                ret.changed = true;
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                        }
                    }
                }
            }
        }
        catch (Exception ignored)
        {
        }
    }
}
