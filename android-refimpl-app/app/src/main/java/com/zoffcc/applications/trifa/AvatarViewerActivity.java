/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2026 Zoff <zoff@zoff.cc>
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

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.WindowManager;
import android.widget.TextView;

import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy;
import com.bumptech.glide.signature.StringSignatureZ;

import androidx.appcompat.app.AppCompatActivity;
import info.guardianproject.iocipher.File;
import info.guardianproject.iocipher.VirtualFileSystem;

/**
 * Shows one avatar in full screen, with the name below it. It can be zoomed with
 * two fingers. The back button closes it.
 * <p>
 * Open it with AvatarViewerActivity.show().
 */
public class AvatarViewerActivity extends AppCompatActivity
{
    private static final String TAG = "trifa.AvatarViewerAct";

    private static final String EXTRA_VFS_PATH = "vfs_path";
    private static final String EXTRA_NAME = "name";
    // a larger picture is made smaller, so that it can not use up the memory
    private static final int MAX_IMAGE_PX = 2048;

    /**
     * Opens the avatar in full screen. Does nothing if there is no avatar.
     *
     * @param vfs_path the avatar file in the encrypted storage, can be null
     * @param name     shown below the picture
     */
    static void show(final Activity activity, final String vfs_path, final String name)
    {
        try
        {
            if ((vfs_path == null) || (new File(vfs_path).length() < 1))
            {
                return;
            }
            final Intent intent = new Intent(activity, AvatarViewerActivity.class);
            intent.putExtra(EXTRA_VFS_PATH, vfs_path);
            intent.putExtra(EXTRA_NAME, name);
            activity.startActivity(intent);
        }
        catch (Exception e)
        {
            Log.i(TAG, "show:EE:" + e.getMessage());
        }
    }

    @Override
    protected void onCreate(final Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        if (MainActivity.PREF__window_security)
        {
            // no screenshots, and no picture of the avatar in the recent apps list
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }

        try
        {
            final String vfs_path = getIntent().getStringExtra(EXTRA_VFS_PATH);
            if ((vfs_path == null) || (!VirtualFileSystem.get().isMounted()))
            {
                // Android can open this screen again in a new process, there the files are not open yet
                finish();
                return;
            }

            setContentView(R.layout.activity_avatar_viewer);
            HelperStatusBar.set_status_bar_color(this, android.R.color.black);
            ((TextView) findViewById(R.id.avatar_viewer_name)).setText(getIntent().getStringExtra(EXTRA_NAME));
            show_image(new File(vfs_path));
        }
        catch (Throwable t)
        {
            // also catches OutOfMemoryError
            Log.i(TAG, "onCreate:EE:" + t.getMessage());
            finish();
        }
    }

    private void show_image(final File file)
    {
        // a new avatar has the same file name: size and date tell Glide that it is a new picture
        final String version = "_avatar_viewer_" + file.length() + "_" + file.lastModified();
        final GestureImageView image = findViewById(R.id.avatar_viewer_image);
        GlideApp.with(this).
                load(file).
                diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                signature(new StringSignatureZ(version)).
                override(MAX_IMAGE_PX, MAX_IMAGE_PX).
                downsample(DownsampleStrategy.CENTER_INSIDE).
                into(image);
    }
}
