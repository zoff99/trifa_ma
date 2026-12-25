package com.zoffcc.applications.trifa;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.ViewGroup;
import android.widget.ImageView;
import com.bumptech.glide.Priority;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.RequestOptions;
import com.mikepenz.fontawesome_typeface_library.FontAwesome;
import com.mikepenz.iconics.IconicsDrawable;
import com.zoffcc.applications.sorm.Filetransfer;
import com.zoffcc.applications.sorm.FriendList;
import com.zoffcc.applications.sorm.Message;
import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.util.List;
import de.hdodenhof.circleimageview.CircleImageView;
import static com.zoffcc.applications.trifa.HelperFriend.main_get_friend;
import static com.zoffcc.applications.trifa.HelperFriend.set_friend_avatar;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.MainActivity.VFS_ENCRYPT;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_FT_DIRECTION.TRIFA_FT_DIRECTION_OUTGOING;
import static com.zoffcc.applications.trifa.TRIFAGlobals.FRIEND_AVATAR_FILENAME;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VFS_FRIEND_AVATAR_DIR;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VFS_OWN_AVATAR_DIR;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VFS_OWN_AVATAR_DIR_FILENAME_WITH_EXTENSION;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VFS_PREFIX;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VFS_TMP_FILE_DIR;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_KIND.TOX_FILE_KIND_AVATAR;
import static com.zoffcc.applications.trifa.ToxVars.TOX_HASH_LENGTH;

/**
 * Avatars: show them, store them in the VFS and send them to friends.
 * <p>
 * Moved out of HelperGeneric to keep that class smaller.
 */
public class AvatarHelper
{
    private static final String TAG = "trifa.AvatarHelper";

    private static final int PNG_QUALITY = 100;

    // FLOW file-out | out | proc | avatar -> native tox_file_send + tox_file_send_chunk
    public static void send_avatar_to_friend(final long friend_number_)
    {
        final Thread new_thread = new Thread()
        {
            @Override
            public void run()
            {
                try
                {
                    if (MainActivity.VFS_ENCRYPT)
                    {
                        String fname = HelperGeneric.get_vfs_image_filename_own_avatar();

                        // Log.i(TAG, "send_avatar_to_friend:own_avatar_filename:" + fname);

                        if (fname != null)
                        {
                            ByteBuffer avatar_bytes = HelperGeneric.file_to_bytebuffer(fname, true);

                            // Log.i(TAG, "send_avatar_to_friend:avatar_bytes:" + avatar_bytes);

                            if (avatar_bytes != null)
                            {
                                // Log.i(TAG, "android_tox_callback_friend_connection_status_cb_method:avatar_bytes=" + HelperGeneric.bytes_to_hex(avatar_bytes));
                                ByteBuffer hash_bytes = ByteBuffer.allocateDirect(TOX_HASH_LENGTH);
                                int res = MainActivity.tox_hash(hash_bytes, avatar_bytes, avatar_bytes.capacity());

                                // Log.i(TAG, "send_avatar_to_friend:tox_hash:res=" + res);

                                if (res == 0)
                                {
                                    // Log.i(TAG,
                                    //       "android_tox_callback_friend_connection_status_cb_method:hash(1)=" +
                                    //       HelperGeneric.bytes_to_hex(hash_bytes));
                                    // send avatar to friend -------

                                    String avatar_filename_for_remote =
                                            "avatar" + HelperGeneric.get_g_opts("VFS_OWN_AVATAR_FILE_EXTENSION");

                                    long filenum = MainActivity.tox_file_send(friend_number_,
                                                                              TOX_FILE_KIND_AVATAR.value,
                                                                              avatar_bytes.capacity(), hash_bytes,
                                                                              avatar_filename_for_remote,
                                                                              avatar_filename_for_remote.length());

                                    if (filenum < 0)
                                    {
                                        Log.i(TAG, "Send_own_Avatar: error " + filenum);
                                        return;
                                    }

                                    //Log.i(TAG, "send_avatar_to_friend:filenum=" + filenum + " fname=" +
                                    //           avatar_filename_for_remote);
                                    // save FT to db ---------------
                                    Filetransfer ft_avatar_outgoing = new Filetransfer();
                                    ft_avatar_outgoing.tox_public_key_string = HelperFriend.tox_friend_get_public_key__wrapper(
                                            friend_number_);
                                    ft_avatar_outgoing.path_name = VFS_PREFIX + VFS_TMP_FILE_DIR + "/" + "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b852";
                                    ft_avatar_outgoing.file_name = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b851";
                                    ft_avatar_outgoing.direction = TRIFA_FT_DIRECTION_OUTGOING.value;
                                    ft_avatar_outgoing.file_number = filenum;
                                    ft_avatar_outgoing.kind = TOX_FILE_KIND_AVATAR.value;
                                    ft_avatar_outgoing.filesize = avatar_bytes.capacity();
                                    long rowid = HelperFiletransfer.insert_into_filetransfer_db(ft_avatar_outgoing);
                                    ft_avatar_outgoing.id = rowid;
                                }
                                else
                                {
                                    // Log.i(TAG, "send_avatar_to_friend:tox_hash res=" + res);
                                }
                            }
                        }
                    }
                    else
                    {
                        // TODO: write code
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                    Log.i(TAG, "send_avatar_to_friend:EE01:" + e.getMessage());
                }
            }
        };
        new_thread.start();
    }

    public static void send_avatar_to_all_friends()
    {
        try
        {
            List<com.zoffcc.applications.sorm.FriendList> fl = DBHelperFriend.__db__list_friends();

            if (fl != null)
            {
                if (fl.size() > 0)
                {
                    int i = 0;
                    for (i = 0; i < fl.size(); i++)
                    {
                        FriendList n = (FriendList) fl.get(i);
                        // iterate over all online friends, and send them our new avatar
                        if (!(n.TOX_CONNECTION != TOX_CONNECTION_NONE.value))
                        {
                            continue;
                        }
                        // Log.i(TAG, "select_avatar:send_avatar_to_friend:online:i=" + i);
                        send_avatar_to_friend(
                                HelperFriend.tox_friend_by_public_key__wrapper(n.tox_public_key_string));

                    }
                }
            }
        }
        catch (Exception ignored)
        {
        }
    }

    public static void del_own_avatar()
    {
        VfsFiles.delete_vfs_file(VFS_PREFIX + VFS_OWN_AVATAR_DIR + "/", VFS_OWN_AVATAR_DIR_FILENAME_WITH_EXTENSION);
    }

    /** @return the VFS directory where the avatar of this friend is saved, with a "/" at the end */
    static String friend_avatar_dir(final String pubkey)
    {
        return VFS_PREFIX + VFS_FRIEND_AVATAR_DIR + pubkey + "/";
    }

    /** Creates the identicon for this friend and saves it as the avatar of the friend. */
    static void create_avatar_identicon_for_pubkey(final String pubkey)
    {
        try
        {
            if (pubkey.length() >= ToxVars.TOX_PUBLIC_KEY_SIZE * 2)
            {
                final Bitmap bitmap = Identicon.create_bitmap(
                        pubkey.substring(0, (ToxVars.TOX_PUBLIC_KEY_SIZE * 2)));
                final String path_name = friend_avatar_dir(pubkey);
                save_avatar_bitmap(bitmap, path_name, FRIEND_AVATAR_FILENAME, pubkey);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "create_avatar_identicon_for_pubkey:EE:" + e.getMessage());
        }
    }

    /** Saves the bitmap as PNG file in the VFS and sets it as the avatar of the friend. */
    private static void save_avatar_bitmap(Bitmap bitmap, String vfs_path, String vfs_filename, String pubkey)
    {
        info.guardianproject.iocipher.File path = new info.guardianproject.iocipher.File(vfs_path);
        path.mkdirs();
        info.guardianproject.iocipher.File imageFile = new info.guardianproject.iocipher.File(path, vfs_filename);
        info.guardianproject.iocipher.FileOutputStream out = null;
        try
        {
            out = new info.guardianproject.iocipher.FileOutputStream(imageFile);
            bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, out);
            out.flush();
            out.close();

            set_friend_avatar(pubkey, vfs_path, vfs_filename, null);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static void update_display_friend_avatar(String friend_pubkey, String avatar_path_name, String avatar_file_name)
    {
        // TODO: update entry in main friendlist (if visible)
        //       or in chat view (if visible)
        HelperFriend.update_single_friend_in_friendlist_view(
                main_get_friend(tox_friend_by_public_key__wrapper(friend_pubkey)));
    }

    static String get_vfs_image_filename_friend_avatar(String friend_pubkey)
    {
        try
        {
            FriendList f = (FriendList) DBHelperFriend.__db__get_friend_by_pubkey(friend_pubkey);
            return f.avatar_pathname + "/" + f.avatar_filename;
        }
        catch (Exception e)
        {
            return null;
        }
    }

    static String get_vfs_image_filename_friend_avatar(long friendnum)
    {
        try
        {
            FriendList f = (FriendList) DBHelperFriend.__db__get_friend_by_pubkey(HelperFriend.tox_friend_get_public_key__wrapper(friendnum));

            if (f.avatar_pathname == null)
            {
                return null;
            }

            if (f.avatar_filename == null)
            {
                return null;
            }

            return f.avatar_pathname + "/" + f.avatar_filename;
        }
        catch (Exception e)
        {
            return null;
        }
    }

    static void put_vfs_image_on_imageview_real(Context c, ImageView v, Drawable placholder, String vfs_image_filename, boolean force_update, boolean is_friend_avatar, FriendList fl)
    {
        try
        {
            // Log.i(TAG, "put_vfs_image_on_imageview:" + vfs_image_filename);
            if (MainActivity.VFS_ENCRYPT)
            {
                info.guardianproject.iocipher.File f1 = new info.guardianproject.iocipher.File(vfs_image_filename);
                // info.guardianproject.iocipher.FileInputStream fis = new info.guardianproject.iocipher.FileInputStream(f1);

                //byte[] byteArray = new byte[(int) f1.length()];
                // fis.read(byteArray, 0, (int) f1.length());

                if (placholder == null)
                {
                    if (is_friend_avatar)
                    {
                        GlideApp.with(c).load(f1).placeholder(R.drawable.round_loading_animation).diskCacheStrategy(
                                DiskCacheStrategy.RESOURCE).signature(new com.bumptech.glide.signature.StringSignatureZ(
                                "_avatar_" + fl.avatar_pathname + "/" + fl.avatar_filename + "_" +
                                fl.avatar_update_timestamp)).skipMemoryCache(false).into(v);
                    }
                    else
                    {
                        GlideApp.with(c).load(f1).placeholder(R.drawable.round_loading_animation).diskCacheStrategy(
                                DiskCacheStrategy.RESOURCE).skipMemoryCache(force_update).into(v);
                    }
                }
                else
                {
                    if (is_friend_avatar)
                    {
                        GlideApp.with(c).load(f1).placeholder(placholder).diskCacheStrategy(
                                DiskCacheStrategy.RESOURCE).signature(new com.bumptech.glide.signature.StringSignatureZ(
                                "_avatar_" + fl.avatar_pathname + "/" + fl.avatar_filename + "_" +
                                fl.avatar_update_timestamp)).skipMemoryCache(false).into(v);
                    }
                    else
                    {
                        GlideApp.with(c).load(f1).placeholder(placholder).diskCacheStrategy(
                                DiskCacheStrategy.RESOURCE).skipMemoryCache(force_update).into(v);
                    }
                }
            }
            else
            {
                File f1 = new File(vfs_image_filename);
                java.io.FileInputStream fis = new java.io.FileInputStream(f1);
                byte[] byteArray = new byte[(int) f1.length()];
                fis.read(byteArray, 0, (int) f1.length());
                GlideApp.with(c).load(byteArray).placeholder(placholder).diskCacheStrategy(
                        DiskCacheStrategy.RESOURCE).skipMemoryCache(force_update).into(v);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "put_vfs_image_on_imageview:EE1:" + e.getMessage());
        }
    }

    public static void fill_own_avatar_icon(Context context, CircleImageView img_avatar)
    {
        final Drawable d_lock = new IconicsDrawable(context).icon(FontAwesome.Icon.faw_lock).color(
                context.getResources().getColor(R.color.colorPrimaryDark)).sizeDp(50);
        img_avatar.setImageDrawable(d_lock);

        try
        {
            if (VFS_ENCRYPT)
            {
                String fname = HelperGeneric.get_vfs_image_filename_own_avatar();

                info.guardianproject.iocipher.File f1 = null;
                try
                {
                    if (fname != null)
                    {
                        f1 = new info.guardianproject.iocipher.File(fname);
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                if ((f1 != null) && (fname != null))
                {
                    if (f1.length() > 0)
                    {
                        final RequestOptions glide_options = new RequestOptions().fitCenter();
                        GlideApp.with(context).load(f1).diskCacheStrategy(DiskCacheStrategy.RESOURCE).skipMemoryCache(
                                false).apply(glide_options).into(img_avatar);
                    }
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static void fill_friend_avatar_icon(Message m, Context context, CircleImageView img_avatar)
    {
        final Drawable d_lock = new IconicsDrawable(context).icon(FontAwesome.Icon.faw_lock).color(
                context.getResources().getColor(R.color.colorPrimaryDark)).sizeDp(50);
        img_avatar.setImageDrawable(d_lock);

        try
        {
            if (VFS_ENCRYPT)
            {
                FriendList fl = (FriendList) DBHelperFriend.__db__get_friend_by_pubkey_row(m.tox_friendpubkey);

                info.guardianproject.iocipher.File f1 = null;
                try
                {
                    f1 = new info.guardianproject.iocipher.File(fl.avatar_pathname + "/" + fl.avatar_filename);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                if ((f1 != null) && (fl.avatar_pathname != null))
                {
                    if (f1.length() > 0)
                    {
                        final RequestOptions glide_options = new RequestOptions().fitCenter();
                        GlideApp.with(context).load(f1).diskCacheStrategy(DiskCacheStrategy.RESOURCE).signature(
                                new com.bumptech.glide.signature.StringSignatureZ(
                                        "_avatar_" + fl.avatar_pathname + "/" + fl.avatar_filename + "_" +
                                        fl.avatar_update_timestamp)).skipMemoryCache(false).apply(
                                glide_options).priority(Priority.HIGH).into(img_avatar);
                    }
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static void set_avatar_img_height_in_chat(CircleImageView v)
    {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        p.height = (int) HelperGeneric.dp2px(ScaledSizes.get(ScaledSizes.MESSAGE_AVATAR_HEIGHT_COMPACT_DP));
        v.setLayoutParams(p);
    }

    /**
     * Looks up the friend with this public key and checks that the friend has
     * an avatar file with content.
     *
     * @return the friend, or null when the key is no friend or there is no usable avatar file
     */
    static FriendList friend_with_avatar_file(final String friend_pubkey)
    {
        try
        {
            final FriendList friend = (FriendList) DBHelperFriend.__db__get_friend_by_pubkey(friend_pubkey);

            if ((friend.avatar_filename == null) || (friend.avatar_pathname == null))
            {
                return null;
            }

            final info.guardianproject.iocipher.File avatar_file = new info.guardianproject.iocipher.File(
                    friend.avatar_pathname + "/" + friend.avatar_filename);
            if (avatar_file.length() > 0)
            {
                return friend;
            }
        }
        catch (Exception e)
        {
            // no such friend, or the avatar file can not be read: treated as "no avatar"
        }
        return null;
    }
}
