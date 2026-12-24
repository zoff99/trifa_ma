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

import android.content.Context;
import android.graphics.Outline;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;
import android.view.ViewOutlineProvider;

import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

/**
 * The settings row "Chat background", with a small picture of the background.
 * A tap opens ChatBackgroundActivity, see SettingsActivity.
 */
public class ChatBackgroundPreference extends Preference
{
    private static final String TAG = "trifa.ChatBgPreference";

    private static final int CORNER_DP = 7;

    public ChatBackgroundPreference(Context context, AttributeSet attrs)
    {
        super(context, attrs);
        setWidgetLayoutResource(R.layout.chat_background_preference_picture);
        update();
    }

    /** Call this when the background may have changed. */
    void update()
    {
        try
        {
            final boolean own_photo = (ChatBackground.has_photo(getContext())) && (ChatBackground.is_photo_file_there());
            setSummary(own_photo ? R.string.chat_background_own_photo : R.string.chat_background_default);
            // draw the row again, also if the text is the same: it can be another photo
            notifyChanged();
        }
        catch (Exception e)
        {
            Log.i(TAG, "update:EE:" + e.getMessage());
        }
    }

    @Override
    public void onBindViewHolder(PreferenceViewHolder holder)
    {
        super.onBindViewHolder(holder);
        try
        {
            final View picture = holder.findViewById(R.id.chat_background_picture);
            if (picture == null)
            {
                return;
            }
            picture.setOutlineProvider(new ViewOutlineProvider()
            {
                @Override
                public void getOutline(View view, Outline outline)
                {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), HelperGeneric.dp2px(CORNER_DP));
                }
            });
            picture.setClipToOutline(true);
            ChatBackground.show_on(picture);
        }
        catch (Exception e)
        {
            Log.i(TAG, "onBindViewHolder:EE:" + e.getMessage());
        }
    }
}
