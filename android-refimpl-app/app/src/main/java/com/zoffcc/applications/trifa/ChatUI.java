/*
 * Original conversation UI for TRIfA.
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 * All conversation icons and wallpaper in this redesign are original project
 * resources. No third-party logos, artwork, fonts, or proprietary assets are used.
 */
package com.zoffcc.applications.trifa;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import com.zoffcc.applications.sorm.Message;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SearchView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;
import com.vanniktech.emoji.EmojiEditText;
import com.vanniktech.emoji.EmojiPopup;

/** Presentation only: existing adapters keep ownership of data and click handlers. */
final class ChatUI
{
    /** Text size of the name in the chat header, in sp, before the font scale is applied. */
    private static final float HEADER_TEXT_SIZE_SP = 19f;


    // ---- named constants (extracted from inline magic numbers) ----
    private static final int HEADER_PAD_BOTTOM_DP = 3;
    private static final int TO_RIGHT_DP = 4;
    private static final int MENU_PARTICIPANTS = 5;
    private static final int LOCK_RIGHT_DP = 5;
    private static final int LABEL_PAD_V_DP = 5;
    private static final int BUBBLE_PAD_BOTTOM_DP = 5;
    private static final int MENU_ADD_FRIEND = 6;
    private static final int EXT_LEN_MAX = 6;
    private static final int BUBBLE_PAD_TOP_DP = 6;
    private static final int TINT_ALPHA_NIGHT = 0x33000000;
    private static final int TINT_ALPHA_DAY = 0x1F000000;
    private static final int INPUT_RADIUS_DP = 22;
    private static final float INPUT_STROKE_DP = 1.5f;
    private static final int PUBKEY_LEN_MIN = 10;
    private static final float TO_TEXT_SP = 11.5f;
    private static final int NAME_TEXT_SP = 14;
    private static final int NAME_MAX_W_DP = 220;
    private static final int BUBBLE_PAD_H_DP = 9;
    private static final int CHIP_RADIUS_DP = 9;
    private static final int PEER_PAD_H_DP = 7;
    private static final int REQ_RECORD_AUDIO = 42001;
    private static final int LABEL_PAD_H_DP = 12;
    private static final int BUBBLE_FAR_MARGIN_DP = 48;
    private static final int BODY_MIN_W_DP = 160;
    private static final int BODY_SIDE_SPACE_DP = 92;
    private static final int DATE_TEXT_SP = 11;
    /** The short key and "private" on a private message line are drawn a bit smaller. */
    private static final float PRIVATE_META_SCALE = 0.85f;

    // File bubbles: the card content is 280dp wide (layout id ft_card_inner).
    // On small screens it must get narrower, or the right side (with the time)
    // is cut off. These are the parts of the screen width the card can not use.
    private static final int FILE_CARD_MAX_WIDTH_DP = 280;
    private static final int FILE_BUBBLE_EDGE_MARGIN_DP = 8;
    private static final int FILE_BUBBLE_FAR_MARGIN_DP = 48;
    private static final int FILE_BUBBLE_PADDING_DP = 9;

    // Header presence line: dot in front of the online text, and how much
    // the avatar and the name fade while the friend is offline.
    private static final String PRESENCE_DOT = "\u25CF ";
    private static final float PRESENCE_ALPHA_FULL = 1.0f;
    private static final float PRESENCE_ALPHA_AVATAR_OFFLINE = 0.55f;
    private static final float PRESENCE_ALPHA_NAME_OFFLINE = 0.75f;

    static final int FRIEND = 0;
    static final int CONFERENCE = 1;
    static final int GROUP = 2;
    private ChatUI()
    {
    }

    static int color(Context c, int id)
    {
        return ContextCompat.getColor(c, id);
    }

    static int color(View v, int id)
    {
        return color(v.getContext(), id);
    }

    static boolean night(Context c)
    {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    static int textColor(Context c)
    {
        return ContextCompat.getColor(c, night(c) ? R.color.chat_text_dark : R.color.chat_text);
    }

    static int metadataColor(Context c)
    {
        return ContextCompat.getColor(c, night(c) ? R.color.chat_metadata_dark : R.color.chat_metadata);
    }

    static int linkColor(Context c)
    {
        return ContextCompat.getColor(c, night(c) ? R.color.chat_link_dark : R.color.chat_link);
    }

    static int readColor(Context c)
    {
        // Keep read receipts on the theme-aware palette instead of reusing the
        // day color on dark outgoing bubbles.
        return ContextCompat.getColor(c, night(c) ? R.color.chat_read_dark : R.color.chat_read);
    }

    /**
     * The group chat header has a menu (hamburger) button on the left, which
     * already leaves some space. Pull the avatar closer to it, so the gap
     * between the button and the round icon is small.
     */
    static void tightenHeaderAvatarGap(final Activity a)
    {
        try
        {
            final View avatar = a.findViewById(R.id.chat_avatar);
            final View avatar_frame = (View) avatar.getParent();
            final View header = (View) avatar_frame.getParent();

            // no extra space left of the avatar ...
            final ViewGroup.MarginLayoutParams frame_lp = (ViewGroup.MarginLayoutParams) avatar_frame.getLayoutParams();
            frame_lp.setMarginStart(a.getResources().getDimensionPixelSize(R.dimen.chat_header_avatar_margin_start_group));
            avatar_frame.setLayoutParams(frame_lp);

            // ... and the whole header moves back a little. This is done on the
            // header, not on the avatar, because a view is cut off at the edge of its parent.
            final ViewGroup.MarginLayoutParams header_lp = (ViewGroup.MarginLayoutParams) header.getLayoutParams();
            header_lp.setMarginStart(a.getResources().getDimensionPixelSize(R.dimen.chat_header_group_shift_start));
            header.setLayoutParams(header_lp);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static void setup(final AppCompatActivity a, final int kind, final SearchView search)
    {
        a.getSupportActionBar().setDisplayShowTitleEnabled(false);
        // No back arrow in the header: it took space from the name. The
        // system back button and the back gesture still close the chat.
        if (kind == GROUP)
        {
            tightenHeaderAvatarGap(a);
        }
        setup_header_menu(a, kind, search);
        final View headerText = a.findViewById(R.id.chat_header_text);
        headerText.setOnClickListener(v ->
        {
            if (kind == FRIEND)
            {
                setup_repeatedBlock1(a);
            }
            else
            {
                // Group name / active users opens the info page of the chat,
                // not the 3-dot menu. The menu is still on the 3-dot button.
                openChatInfo(a, kind);
            }
        });
        final TextView oldTitle = a.findViewById(R.id.ml_maintext);
        oldTitle.addTextChangedListener(new SimpleWatcher()
        {
            @Override public void afterTextChanged(Editable s)
            {
                String[] parts = s.toString().split("\\n", 2);
                if (kind == FRIEND)
                {
                    setHeader(a, parts[0], null);
                    ((MessageListActivity) a).refresh_friend_presence();
                }
                else
                {
                    setHeader(a, parts[0], parts.length > 1 ? parts[1] : "");
                }
            }
        });
        final TextView typing = a.findViewById(R.id.ml_friend_typing);
        typing.addTextChangedListener(new SimpleWatcher()
        {
            @Override public void afterTextChanged(Editable s)
            {
                typing.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
            }
        });
        final ImageView avatar = a.findViewById(R.id.chat_avatar);
        if (kind != FRIEND)
        {
            // A group or conference is many people, not one person. Show the
            // group symbol on its own, big enough to read inside the round
            // avatar, instead of a single person with a tiny badge on top.
            // chat_avatar is a CircleImageView, which has two rules:
            //  - it only accepts CENTER_CROP, every other scale type throws
            //  - padding shrinks the whole circle, not just the picture
            // So we neither set a scale type nor padding here. The spacing
            // around the symbol is part of the drawable itself.
            avatar.setImageResource(R.drawable.chat_ic_group_avatar);
            avatar.setPadding(0, 0, 0, 0);
            avatar.setColorFilter(color(a, R.color.chat_on_header));
            avatar.setContentDescription(a.getString(R.string.chat_participants));
            a.findViewById(R.id.chat_avatar_badge).setVisibility(View.GONE);
        }
        else
        {
            avatar.setColorFilter(Color.WHITE);
        }
        // The round avatar is part of the header, so it does the same as
        // tapping the name next to it: open the info page of this chat.
        avatar.setClickable(true);
        avatar.setFocusable(true);
        avatar.setOnClickListener(v ->
        {
            if (kind == FRIEND)
            {
                setup_repeatedBlock1(a);
            }
            else
            {
                openChatInfo(a, kind);
            }
        });

        setupComposer(a, kind);
        if (kind == FRIEND)
        {
            ((MessageListActivity) a).refresh_friend_presence();
        }
    }

    /** Part of setup(): sets up the header buttons and the status bar color. */
    private static void setup_header_menu(final AppCompatActivity a, final int kind, final SearchView search)
    {
        try
        {
            a.getWindow().setStatusBarColor(color(a.findViewById(R.id.toolbar), night(a) ? R.color.chat_header_dark : R.color.chat_header));
            final View bar = a.findViewById(R.id.chat_search_bar);
            search.setIconifiedByDefault(false);
            search.setQueryHint(a.getString(R.string.main_search_hint));
            // the text field inside the SearchView. Its id comes from the appcompat library and is
            // reached through the app R class, like every other library resource in this project.
            final TextView searchText = search.findViewById(R.id.search_src_text);
            if (searchText != null)
            {
                // the same text size as the message input box, a small placeholder
                TextSizes.apply_search_text_size(searchText);
                search.setQueryHint(TextSizes.search_hint(search.getQueryHint()));
                searchText.setTextColor(textColor(a));
                searchText.setHintTextColor(metadataColor(a));
            }
            a.findViewById(R.id.chat_search_close).setOnClickListener(v ->
            {
                search.setQuery("", false);
                bar.setVisibility(View.GONE);
                search.clearFocus();
            });
            final Runnable openSearch = () ->
            {
                bar.setVisibility(View.VISIBLE);
                search.setIconified(false);
                search.requestFocus();
            };
            final ImageButton more = a.findViewById(R.id.chat_more);
            more.setOnClickListener(v ->
            {
                PopupMenu menu = new PopupMenu(a, v);
                menu.getMenu().add(0, 1, 0, R.string.chat_search);
                if (kind != FRIEND)
                {
                    menu.getMenu().add(0, MENU_PARTICIPANTS, 1, R.string.chat_participants);
                    if ((kind == GROUP) || (kind == CONFERENCE))
                    {
                        // groups and old PGC conferences can invite friends
                        menu.getMenu().add(0, MENU_ADD_FRIEND, 2, a.getString(R.string.add_friend_activity_name));
                    }
                }
                menu.setOnMenuItemClickListener(item ->
                {
                    switch (item.getItemId())
                    {
                        case 1: openSearch.run(); return true;
                        case MENU_PARTICIPANTS:
                            if (kind == GROUP)
                            {
                                if (MainActivity.group_message_list_activity.group_peer_panel != null)
                                {
                                    MainActivity.group_message_list_activity.group_peer_panel.open();
                                }
                            }
                            else
                            {
                                MainActivity.conference_message_list_activity.conference_message_drawer.openDrawer();
                            }
                            return true;
                        case MENU_ADD_FRIEND: a.findViewById(R.id.add_friend_conference).performClick(); return true;
                    }
                    return false;
                });
                menu.show();
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- extracted repeated block (was duplicated 2 times in setup) ----
    private static void setup_repeatedBlock1(AppCompatActivity a)
    {
        Intent i = new Intent(a, FriendInfoActivity.class);
        i.putExtra("friendnum", ((MessageListActivity) a).get_current_friendnum());
        a.startActivity(i);
    }

    /**
     * Open the info page that belongs to this chat:
     *   group      -> GroupInfoActivity
     *   conference -> ConferenceInfoActivity
     * Called when the user taps the chat name in the top bar.
     */
    static void openChatInfo(AppCompatActivity a, int kind)
    {
        try
        {
            if (kind == GROUP)
            {
                Intent i = new Intent(a, GroupInfoActivity.class);
                i.putExtra("group_id", ((GroupMessageListActivity) a).get_current_group_id());
                a.startActivity(i);
            }
            else if (kind == CONFERENCE)
            {
                Intent i = new Intent(a, ConferenceInfoActivity.class);
                i.putExtra("conf_id", ((ConferenceMessageListActivity) a).conf_id);
                a.startActivity(i);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static void setHeader(Activity a, String title, String subtitle)
    {
        ((TextView) a.findViewById(R.id.chat_title)).setText(title == null ? "" : title);
        if (subtitle != null)
        {
            ((TextView) a.findViewById(R.id.chat_subtitle)).setText(subtitle);
            a.findViewById(R.id.chat_subtitle).setVisibility(subtitle.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    static void friendAvatar(Activity a, String pubkey)
    {
        Message m = new Message();
        m.tox_friendpubkey = pubkey;
        de.hdodenhof.circleimageview.CircleImageView avatar = a.findViewById(R.id.chat_avatar);
        avatar.clearColorFilter();
        AvatarHelper.fill_friend_avatar_icon(m, a, avatar);
    }

    static void friendPresence(Activity a, boolean online, int toxUserStatus, long lastOnlineMillis)
    {
        String text;
        int color = R.color.chat_presence_offline;
        if (online)
        {
            int label = R.string.chat_online;
            color = R.color.chat_presence_online;
            if (toxUserStatus == 1)
            {
                label = R.string.chat_away;
                color = R.color.chat_presence_away;
            }
            else if (toxUserStatus == 2)
            {
                label = R.string.chat_busy;
                color = R.color.chat_presence_busy;
            }
            text = PRESENCE_DOT + a.getString(label);
        }
        else
        {
            text = lastSeenText(a, lastOnlineMillis);
        }

        try
        {
            TextView subtitle = a.findViewById(R.id.chat_subtitle);
            subtitle.setText(text);
            subtitle.setTextColor(ContextCompat.getColor(a, color));
            subtitle.setTypeface(null, online ? Typeface.BOLD : Typeface.NORMAL);
            subtitle.setVisibility(View.VISIBLE);

            // An offline friend looks "switched off": dimmed avatar and name
            a.findViewById(R.id.chat_avatar).setAlpha(online ? PRESENCE_ALPHA_FULL : PRESENCE_ALPHA_AVATAR_OFFLINE);
            a.findViewById(R.id.chat_title).setAlpha(online ? PRESENCE_ALPHA_FULL : PRESENCE_ALPHA_NAME_OFFLINE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Short relative time like "2 hr. ago", "yesterday" or a date, in the
     * user's language. Used by the chat header and the main list.
     */
    static CharSequence shortTimeAgo(long timeMillis, long nowMillis)
    {
        return DateUtils.getRelativeTimeSpanString(timeMillis, nowMillis, DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE);
    }

    /**
     * Text for the chat header while the friend is offline, for example
     * "Seen 2 hr. ago". If the time is not known, only "Offline"
     * is shown. The database can still hold the "online now" marker for
     * a friend that just went offline, which is also treated as unknown.
     */
    static String lastSeenText(Activity a, long lastOnlineMillis)
    {
        try
        {
            if (lastOnlineMillis == TRIFAGlobals.LAST_ONLINE_TIMSTAMP_ONLINE_NOW)
            {
                return a.getString(R.string.chat_offline);
            }
            if (lastOnlineMillis <= TRIFAGlobals.LAST_ONLINE_TIMSTAMP_ONLINE_OFFLINE)
            {
                return a.getString(R.string.chat_never_seen);
            }

            final long now = System.currentTimeMillis();
            if (now - lastOnlineMillis < DateUtils.MINUTE_IN_MILLIS)
            {
                return a.getString(R.string.chat_last_seen_just_now);
            }

            CharSequence ago = shortTimeAgo(lastOnlineMillis, now);
            return a.getString(R.string.chat_last_seen, ago);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return a.getString(R.string.chat_offline);
        }
    }

    /**
     * Text size for the message input box, following the app setting
     * "font size" (the same setting the message bubbles use).
     * The sizes are in TextSizes.INPUT_TEXT_SP.
     */
    static float composerTextSize()
    {
        return TextSizes.get(TextSizes.INPUT_TEXT_SP);
    }

    /**
     * Apply the text size to the message input. Used by all three chat
     * screens; in the group chat this is also the private message input,
     * because private messages are typed in the same box.
     */
    static void applyComposerFontSize(Activity a)
    {
        final EditText input = a.findViewById(R.id.ml_new_message);
        if (input != null)
        {
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, composerTextSize());
            applyComposerEmojiSize(input);
        }
    }

    /**
     * The emoji in the message input follow its text size
     * (TextSizes.INPUT_EMOJI_SP). The emoji library only takes the size once, when the
     * field is made, so it is set here every time the text size is set.
     * Emoji that are already in the field are drawn again. Never throws.
     */
    private static void applyComposerEmojiSize(EditText input)
    {
        try
        {
            if (!(input instanceof EmojiEditText))
            {
                return;
            }
            final float emoji_px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
                                                             TextSizes.get(TextSizes.INPUT_EMOJI_SP),
                                                             input.getResources().getDisplayMetrics());
            ((EmojiEditText) input).setEmojiSize(Math.round(emoji_px), true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Remember whether the emoji picker is open and refresh the button icon.
     * The state is stored on the button itself (as its tag), so every chat
     * screen keeps its own state without extra fields.
     */
    static void setEmojiPickerOpen(ImageView emoji_button, boolean open)
    {
        emoji_button.setTag(Boolean.valueOf(open));
        updateEmojiButtonIcon(emoji_button);
    }

    /**
     * The button left of the message input toggles between the text keyboard
     * and the emoji picker, so it must show what the NEXT tap will open:
     *   text keyboard active -> smiley  (tap opens the emoji picker)
     *   emoji picker open    -> keyboard (tap opens the text keyboard)
     */
    static void updateEmojiButtonIcon(ImageView emoji_button)
    {
        Object tag = emoji_button.getTag();
        boolean emoji_open = (tag instanceof Boolean) && ((Boolean) tag).booleanValue();

        if (emoji_open)
        {
            emoji_button.setImageResource(R.drawable.chat_ic_keyboard);
            emoji_button.setContentDescription(emoji_button.getContext().getString(R.string.chat_keyboard));
        }
        else
        {
            emoji_button.setImageResource(R.drawable.chat_ic_smile);
            emoji_button.setContentDescription(emoji_button.getContext().getString(R.string.chat_emoji));
        }

        emoji_button.setColorFilter(metadataColor(emoji_button.getContext()));
    }

    static void setupComposer(final AppCompatActivity a, int kind)
    {
        final EditText input = a.findViewById(R.id.ml_new_message);
        applyComposerFontSize(a);
        final ImageButton action = a.findViewById(R.id.ml_button_01);
        final ImageButton emoji = a.findViewById(R.id.insert_emoji);
        updateEmojiButtonIcon(emoji);
        if (kind == CONFERENCE)
        {
            action.setImageResource(R.drawable.chat_ic_send);
            action.setColorFilter(Color.WHITE);
            return;
        }
        final ImageButton record = a.findViewById(R.id.ml_button_recaudio);
        record.setImageResource(R.drawable.chat_ic_mic);
        record.setColorFilter(Color.WHITE);
        final ImageButton lock = a.findViewById(R.id.ml_button_private);
        if (kind == GROUP)
        {
            // Concept A: NGC-only lock button opens the private peer picker
            lock.setVisibility(View.VISIBLE);
            lock.setOnClickListener(v ->
            {
                final GroupMessageListActivity ga = (GroupMessageListActivity) a;
                if (GroupMessageListActivity.ml_is_recording || GroupMessageListActivity.ml_is_rec_ok)
                {
                    // never switch modes while an audio message is recording
                    return;
                }
                // The private recipient stays locked until the user leaves
                // the chat or presses the X on the banner. Opening the
                // picker must therefore NOT change anything on its own: if
                // the picker is cancelled (or no peer is online any more)
                // the old recipient and the current draft stay as they are.
                // The draft is only cleared when a different peer is really
                // picked, see enter_private_mode().
                GroupPrivatePeerPicker.show(ga, ga::enter_private_mode);
            });
        }
        final ViewGroup outer = (ViewGroup) action.getParent().getParent();
        final ViewGroup inputRow = (ViewGroup) action.getParent();
        final int actionIndex = inputRow.indexOfChild(action);
        final Runnable update = () ->
        {
            final boolean editing = (kind == FRIEND) && (((MessageListActivity) a).composer_edit.is_on());
            // no file and no audio message while a message is edited
            final boolean empty = (!editing) && (input.getText().toString().trim().isEmpty());
            // keep the keyboard icon while the emoji picker is open
            updateEmojiButtonIcon(emoji);
            record.setVisibility(empty ? View.VISIBLE : View.GONE);
            action.setImageResource(empty ? R.drawable.chat_ic_attach : R.drawable.chat_ic_send);
            action.setContentDescription(a.getString(empty ? R.string.chat_attach : R.string.chat_send));
            if (empty && action.getParent() != inputRow)
            {
                outer.removeView(action);
                inputRow.addView(action, actionIndex);
                action.setLayoutParams(new LinearLayout.LayoutParams(dp(a, 42), dp(a, 48)));
            }
            else if (!empty && action.getParent() != outer)
            {
                inputRow.removeView(action);
                outer.addView(action);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(a, 50), dp(a, 50));
                p.setMarginStart(dp(a, 6));
                action.setLayoutParams(p);
            }
            action.setBackgroundResource(empty ? android.R.color.transparent : R.drawable.chat_send_bg);
            action.setColorFilter(empty ? metadataColor(a) : Color.WHITE);
            action.setPadding(dp(a, empty ? 10 : 13), dp(a, empty ? 12 : 13), dp(a, empty ? 10 : 13), dp(a, empty ? 12 : 13));
            if (editing)
            {
                action.setImageResource(R.drawable.chat_ic_check);
                action.setContentDescription(a.getString(R.string.chat_background_save));
            }
            if (kind == GROUP)
            {
                ((GroupMessageListActivity) a).attachemnt_instead_of_send = empty;
                applyGroupPrivateComposer(a, input, action, record, lock, empty);
            }
            ComposerLongText.refresh(a, (kind == GROUP), input, action);
        };
        input.addTextChangedListener(new SimpleWatcher()
        {
            @Override public void afterTextChanged(Editable s)
            {
                update.run();
            }
        });
        update.run();
        if (kind == GROUP)
        {
            // let enter/exit_private_mode refresh the composer styling
            ((GroupMessageListActivity) a).composer_update = update;
        }
    }

    /**
     * Concept A: private composer mode for NGC group chats. With a recipient
     * selected the composer shows a peer-colored banner ("Private to name /
     * shortid" plus an exit button), a peer-colored input border, the
     * "Private message..." hint and a peer-colored send button with a lock
     * badge. Group file attach and audio recording are hidden while private:
     * private notes are text only. Called from the composer update loop, so
     * it is safe on every text change and on enter/exit of private mode.
     */
    static void applyGroupPrivateComposer(AppCompatActivity a, EditText input, ImageButton action,
                                          ImageButton record, ImageButton lock, boolean empty)
    {
        final GroupMessageListActivity ga = (GroupMessageListActivity) a;
        final String pubkey = ga.private_target_pubkey;
        final View bar = a.findViewById(R.id.group_private_bar);
        final ViewGroup inputRow = (ViewGroup) input.getParent();
        if (pubkey == null)
        {
            bar.setVisibility(View.GONE);
            lock.setColorFilter(metadataColor(a));
            input.setHint(R.string.chat_input_hint);
            inputRow.setBackgroundResource(R.drawable.chat_input_bg);
            action.setVisibility(View.VISIBLE);
            return;
        }

        final int peerColor = senderColor(a, pubkey);
        // banner tinted with the recipient's peer color
        bar.setVisibility(View.VISIBLE);
        final GradientDrawable barBg = new GradientDrawable();
        barBg.setColor((peerColor & 0x00FFFFFF) | (night(a) ? TINT_ALPHA_NIGHT : TINT_ALPHA_DAY));
        bar.setBackground(barBg);
        ((ImageView) a.findViewById(R.id.group_private_bar_lock)).setColorFilter(peerColor);
        final TextView barText = a.findViewById(R.id.group_private_bar_text);
        String name = ga.private_target_name;
        if (name == null || name.length() == 0)
        {
            name = "*unknown*";
        }
        barText.setText(a.getString(R.string.chat_private_banner, name, shortPeerId(pubkey)));
        barText.setTextColor(peerColor);

        // peer-colored input border + private hint
        input.setHint(R.string.chat_private_input_hint);
        final GradientDrawable inputBg = new GradientDrawable();
        inputBg.setCornerRadius(dp(a, INPUT_RADIUS_DP));
        inputBg.setColor(color(a, R.color.chat_input));
        inputBg.setStroke(Math.max(1, Math.round(a.getResources().getDisplayMetrics().density * INPUT_STROKE_DP)), peerColor);
        inputRow.setBackground(inputBg);

        // the lock button carries the active recipient's color
        lock.setColorFilter(peerColor);

        if (empty)
        {
            // private notes are text only: no group file attach, no audio msg
            action.setVisibility(View.GONE);
            record.setVisibility(View.GONE);
        }
        else
        {
            action.setVisibility(View.VISIBLE);
            final GradientDrawable sendBg = new GradientDrawable();
            sendBg.setShape(GradientDrawable.OVAL);
            sendBg.setColor(peerColor);
            action.setBackground(sendBg);
            // single white-tinted vector (plane + lock badge cutout), the
            // same rendering path as the regular send button
            action.setImageResource(R.drawable.chat_ic_send_private);
            action.setColorFilter(Color.WHITE);
            action.setContentDescription(a.getString(R.string.chat_private_send));
        }
    }

    /**
     * Short peer id for the UI (private msg chip, peer panel, ...):
     * the FIRST 6 chars of the pubkey. Only for showing, never for checks.
     */
    static String shortPeerId(String pubkey)
    {
        return UiFormat.pubkey_short_for_ui(pubkey, HelperGeneric.PUBKEY_SHORT_UI_ID_LEN);










    }

    static int dp(Context c, int value)
    {
        return Math.round(c.getResources().getDisplayMetrics().density * value);
    }

    /**
     * Makes the content of a file bubble (ft_card_inner) narrower when the
     * screen is too small for 280dp. Without this the bubble cuts off the
     * right side of the card, and with it the time.
     * <p>
     * Usable width = screen width - margin on both sides - bubble padding on both sides.
     * The card gets 280dp, or the usable width if that is smaller.
     */
    static void fit_file_card_width(Context c, View row)
    {
        try
        {
            final View card = row.findViewById(R.id.ft_card_inner);
            if (card == null)
            {
                // not a file bubble
                return;
            }

            final int screen_width = c.getResources().getDisplayMetrics().widthPixels;
            final int not_usable = dp(c, FILE_BUBBLE_EDGE_MARGIN_DP)
                                   + dp(c, FILE_BUBBLE_FAR_MARGIN_DP)
                                   + (2 * dp(c, FILE_BUBBLE_PADDING_DP));
            final int usable_width = screen_width - not_usable;

            int card_width = dp(c, FILE_CARD_MAX_WIDTH_DP);
            if ((usable_width > 0) && (usable_width < card_width))
            {
                card_width = usable_width;
            }

            final ViewGroup.LayoutParams params = card.getLayoutParams();
            if ((params != null) && (params.width != card_width))
            {
                params.width = card_width;
                card.setLayoutParams(params);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Open the group peer info screen for a peer label click. */
    static void openGroupPeerInfo(Context c, String groupId, String peerPubkey)
    {
        try
        {
            if (c == null || groupId == null || peerPubkey == null || peerPubkey.length() < PUBKEY_LEN_MIN)
            {
                return;
            }
            final Intent intent = new Intent(c, GroupPeerInfoActivity.class);
            intent.putExtra("peer_pubkey", peerPubkey);
            intent.putExtra("group_id", groupId);
            c.startActivity(intent);
        }
        catch (Exception ignored)
        {
        }
    }

    /**
     * Concept B styling for private messages inside group chats: a slim
     * peer-colored accent bar on the bubble edge plus a lock + peer name +
     * short peer id header line. Outgoing bubbles name the recipient.
     * Safe on recycled rows: injected views are tagged and reused, and
     * hidden again for non-private messages.
     */
    static void bindPrivateGroup(View row, com.zoffcc.applications.sorm.GroupMessage m, boolean outgoing)
    {
        final Context c = row.getContext();
        final ViewGroup bubble = (ViewGroup) row.findViewById(outgoing ? R.id.text_block_group : R.id.m_container);
        final ViewGroup container = (ViewGroup) row.findViewById(R.id.layout_message_container);
        if (bubble == null || container == null)
        {
            return;
        }
        LinearLayout header = (LinearLayout) bubble.findViewWithTag("pm_header");
        View bar = container.findViewWithTag("pm_bar");
        if (m == null || m.private_message != 1)
        {
            if (header != null)
            {
                header.setVisibility(View.GONE);
            }
            if (bar != null)
            {
                bar.setVisibility(View.GONE);
            }
            bubble.setMinimumWidth(0);
            return;
        }
        String pubkey = outgoing ? m.sent_privately_to_tox_group_peer_pubkey : m.tox_group_peer_pubkey;
        if (pubkey == null)
        {
            pubkey = "";
        }
        String name = null;
        try
        {
            name = HelperGroup.tox_group_peer_get_name__wrapper(m.group_identifier, pubkey);
        }
        catch (Exception ignored)
        {
        }
        if (name == null || name.length() == 0 || name.equals("-1"))
        {
            name = (!outgoing && m.tox_group_peername != null && m.tox_group_peername.length() > 0)
                    ? m.tox_group_peername : "*unknown*";
        }
        final String shortId = shortPeerId(pubkey);
        final int peerColor = senderColor(c, pubkey);
        final int meta = metadataColor(c);

        if (header == null)
        {
            header = new LinearLayout(c);
            add_private_chip_views(c, bubble, header);
        }
        style_private_message(row, m, outgoing, c, bubble, header, bar, pubkey, name, shortId);

        // The in-bubble header replaces the legacy peer name row.
        final View peerRow = row.findViewById(R.id.layout_peer_name_container);
        if (peerRow != null)
        {
            peerRow.setVisibility(View.GONE);
        }
    }

    /** Part of bindPrivateGroup(): adds the lock and "To" chip of a private group message. */
    private static void add_private_chip_views(final Context c, final ViewGroup bubble, final LinearLayout header)
    {
        try
        {
            header.setTag("pm_header");
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(android.view.Gravity.CENTER_VERTICAL);
            header.setPadding(0, 0, 0, dp(c, HEADER_PAD_BOTTOM_DP));
            // Lock + "To" + "name / shortid" share the same rounded
            // chip that regular group messages use for the peer name.
            final LinearLayout chip = new LinearLayout(c);
            chip.setTag("pm_chip");
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(android.view.Gravity.CENTER_VERTICAL);
            final ImageView lockView = new ImageView(c);
            lockView.setTag("pm_lock");
            lockView.setImageResource(R.drawable.chat_ic_private_lock);
            lockView.setContentDescription(c.getString(R.string.chat_private_message));
            final LinearLayout.LayoutParams lockLp = new LinearLayout.LayoutParams(dp(c, 12), dp(c, 12));
            lockLp.rightMargin = dp(c, LOCK_RIGHT_DP);
            chip.addView(lockView, lockLp);
            final TextView toView = new TextView(c);
            toView.setTag("pm_to");
            toView.setText(R.string.chat_private_to);
            toView.setTextSize(TypedValue.COMPLEX_UNIT_SP, TO_TEXT_SP);
            toView.setMaxLines(1);
            final LinearLayout.LayoutParams toLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            toLp.rightMargin = dp(c, TO_RIGHT_DP);
            chip.addView(toView, toLp);
            // the name: the only part that may get shorter ("...") when there is no room
            final TextView nameView = new TextView(c);
            nameView.setTag("pm_name");
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, NAME_TEXT_SP);
            Typeface peerTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            if (peerTypeface == Typeface.DEFAULT)
            {
                peerTypeface = Typeface.DEFAULT_BOLD;
            }
            nameView.setTypeface(peerTypeface);
            nameView.setMaxLines(1);
            nameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nameView.setMaxWidth(dp(c, NAME_MAX_W_DP));
            // weight 1: if the row is too wide, only the name shrinks
            chip.addView(nameView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                             ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            // " <middle dot> abc123" (+ " <middle dot> private"): never shortened, names can be the same
            final TextView keyView = new TextView(c);
            keyView.setTag("pm_key");
            keyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, NAME_TEXT_SP);
            keyView.setMaxLines(1);
            chip.addView(keyView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                             ViewGroup.LayoutParams.WRAP_CONTENT));
            header.addView(chip, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                             ViewGroup.LayoutParams.WRAP_CONTENT));
            // wrap_content is needed: without layout params a vertical LinearLayout makes the
            // header match_parent, and the bubble then ignores its width and cuts the name
            bubble.addView(header, 0, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                                                                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of bindPrivateGroup(): colors a private group message as a sand card. */
    private static void style_private_message(final View row, final com.zoffcc.applications.sorm.GroupMessage m, final boolean outgoing, final Context c, final ViewGroup bubble, final LinearLayout header, final View bar, final String pubkey, final String name, final String shortId)
    {
        try
        {
            header.setVisibility(View.VISIBLE);
            // design C: private messages are sand cards (one tint for all peers).
            // In dark mode the sand is bright, so text and names use the light palette.
            final boolean dark = night(c);
            final int privPeerColor = dark ? senderColor(c, pubkey, true) : senderColor(c, pubkey);
            final int privMeta = color(c, R.color.chat_private_meta);
            final int privText = color(c, R.color.chat_private_text);
            final LinearLayout chip = (LinearLayout) header.findViewWithTag("pm_chip");
            chip.setBackground(null);
            chip.setPadding(0, 0, 0, 0);
            ((ImageView) chip.findViewWithTag("pm_lock")).setColorFilter(privPeerColor);
            final TextView toView = (TextView) chip.findViewWithTag("pm_to");
            toView.setVisibility(outgoing ? View.VISIBLE : View.GONE);
            toView.setTextColor(privMeta);
            final TextView nameView = (TextView) chip.findViewWithTag("pm_name");
            final TextView keyView = (TextView) chip.findViewWithTag("pm_key");
            // "Name" in the peer color, then " <middle dot> abc123" (+ " <middle dot> private" on incoming) in grey
            nameView.setText(name);
            nameView.setTextColor(privPeerColor);
            final android.text.SpannableStringBuilder key_label = new android.text.SpannableStringBuilder();
            key_label.append(" \u00B7 ").append(shortId);
            if (!outgoing)
            {
                key_label.append(" \u00B7 ").append(c.getString(R.string.chat_private_label));
            }
            key_label.setSpan(new android.text.style.RelativeSizeSpan(PRIVATE_META_SCALE), 0, key_label.length(),
                              android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            keyView.setText(key_label);
            keyView.setTextColor(privMeta);
            final String clickPubkey = pubkey;
            final String clickGroupId = m.group_identifier;
            final long clickMsgId = m.id;
            // the whole name line (name and key) opens the peer info
            chip.setOnClickListener(v ->
            {
                if (!MainActivity.selected_group_messages.contains(clickMsgId))
                {
                    openGroupPeerInfo(v.getContext(), clickGroupId, clickPubkey);
                }
            });

            // sand bubble; incoming keeps the stripe in the sender's (normal) color
            final int privFill = color(c, outgoing ? R.color.chat_private_out : R.color.chat_private_in);
            bubble.setBackground(ChatGroupStyle.bubble(c, outgoing, privFill,
                                                       outgoing ? 0 : ChatGroupStyle.stripe_color(c, senderColor(c, pubkey), privFill)));
            final TextView body = row.findViewById(R.id.m_text);
            if (body != null)
            {
                body.setTextColor(privText);
            }
            final TextView date = row.findViewById(R.id.date_time);
            if (date != null)
            {
                date.setTextColor(privMeta);
            }
            final ImageView tick = row.findViewById(R.id.m_icon);
            if ((tick != null) && outgoing)
            {
                tick.setColorFilter(privMeta);
            }

            // the old side bar is not used any more
            if (bar != null)
            {
                bar.setVisibility(View.GONE);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Human readable file size, see UiFormat.format_bytes_for_ui(). */
    static String ftSize(long bytes)
    {
        return UiFormat.format_bytes_for_ui(bytes);
    }

    /** Short type label ("PDF", "Image", ...) for ongoing file-transfer bubbles. */
    static String ftTypeLabel(String mime, String filename)
    {
        if (mime != null)
        {
            if (mime.equals("application/pdf"))
            {
                return "PDF";
            }
            if (mime.startsWith("image/"))
            {
                return "Image";
            }
            if (mime.startsWith("audio/"))
            {
                return "Audio";
            }
            if (mime.startsWith("video/"))
            {
                return "Video";
            }
            if (mime.startsWith("text/"))
            {
                return "Text";
            }
        }
        try
        {
            final int dot = filename.lastIndexOf('.');
            if (dot >= 0 && dot < filename.length() - 1 && filename.length() - dot <= EXT_LEN_MAX)
            {
                return filename.substring(dot + 1).toUpperCase(Locale.US);
            }
        }
        catch (Exception ignored)
        {
        }
        return "File";
    }

    /** Kind of a file, used to pick the tile color and the Material icon. */
    static final int FT_KIND_VIDEO = 0;
    static final int FT_KIND_IMAGE = 1;
    static final int FT_KIND_AUDIO = 2;
    static final int FT_KIND_PDF = 3;
    static final int FT_KIND_DOC = 4;
    static final int FT_KIND_SHEET = 5;
    static final int FT_KIND_SLIDES = 6;
    static final int FT_KIND_ARCHIVE = 7;
    static final int FT_KIND_APK = 8;
    static final int FT_KIND_CODE = 9;
    static final int FT_KIND_OTHER = 10;

    /** Solid tile colors per file kind (same in light and dark mode). */
    private static final int FT_COLOR_VIDEO = 0xFFE5734A;
    private static final int FT_COLOR_IMAGE = 0xFF8E5CD9;
    private static final int FT_COLOR_AUDIO = 0xFF2A9D8F;
    private static final int FT_COLOR_PDF = 0xFFD64545;
    private static final int FT_COLOR_DOC = 0xFF4A7BD6;
    private static final int FT_COLOR_ARCHIVE = 0xFFE0A93B;
    private static final int FT_COLOR_OTHER = 0xFF7B8B94;

    /** Corner radius of the file tile in dp. */
    private static final int FT_TILE_RADIUS_DP = 12;

    /** File name extensions that belong to a kind. */
    private static final String[] FT_EXT_DOC = {"txt", "md", "doc", "docx", "odt", "rtf"};
    private static final String[] FT_EXT_SHEET = {"xls", "xlsx", "ods", "csv"};
    private static final String[] FT_EXT_SLIDES = {"ppt", "pptx", "odp"};
    private static final String[] FT_EXT_ARCHIVE = {"zip", "rar", "7z", "tar", "gz", "bz2", "xz"};
    private static final String[] FT_EXT_APK = {"apk"};
    private static final String[] FT_EXT_CODE = {"json", "xml", "html", "js", "java", "py", "c", "cpp", "kt", "sh"};

    private static boolean ftExtIn(String filename, String[] list)
    {
        try
        {
            final int dot = filename.lastIndexOf('.');
            if (dot < 0 || dot >= filename.length() - 1)
            {
                return false;
            }
            final String ext = filename.substring(dot + 1).toLowerCase(Locale.US);
            for (String candidate : list)
            {
                if (candidate.equals(ext))
                {
                    return true;
                }
            }
        }
        catch (Exception ignored)
        {
        }
        return false;
    }

    /** Finds the file kind from mime type first, then from the file name. */
    static int ftKind(String mime, String filename)
    {
        if (mime != null)
        {
            if (mime.startsWith("video/"))
            {
                return FT_KIND_VIDEO;
            }
            if (mime.startsWith("image/"))
            {
                return FT_KIND_IMAGE;
            }
            if (mime.startsWith("audio/"))
            {
                return FT_KIND_AUDIO;
            }
            if (mime.equals("application/pdf"))
            {
                return FT_KIND_PDF;
            }
        }
        if (filename == null)
        {
            return FT_KIND_OTHER;
        }
        if (ftExtIn(filename, FT_EXT_SHEET))
        {
            return FT_KIND_SHEET;
        }
        if (ftExtIn(filename, FT_EXT_SLIDES))
        {
            return FT_KIND_SLIDES;
        }
        if (ftExtIn(filename, FT_EXT_ARCHIVE))
        {
            return FT_KIND_ARCHIVE;
        }
        if (ftExtIn(filename, FT_EXT_APK))
        {
            return FT_KIND_APK;
        }
        if (ftExtIn(filename, FT_EXT_CODE))
        {
            return FT_KIND_CODE;
        }
        if ((mime != null && mime.startsWith("text/")) || ftExtIn(filename, FT_EXT_DOC))
        {
            return FT_KIND_DOC;
        }
        return FT_KIND_OTHER;
    }

    /** Material icon for the file type tile. */
    static int ftTypeIcon(String mime, String filename)
    {
        switch (ftKind(mime, filename))
        {
            case FT_KIND_VIDEO:
                return R.drawable.chat_ic_ft_video;
            case FT_KIND_IMAGE:
                return R.drawable.chat_ic_ft_image;
            case FT_KIND_AUDIO:
                return R.drawable.chat_ic_ft_audio;
            case FT_KIND_PDF:
                return R.drawable.chat_ic_ft_pdf;
            case FT_KIND_DOC:
                return R.drawable.chat_ic_ft_doc;
            case FT_KIND_SHEET:
                return R.drawable.chat_ic_ft_sheet;
            case FT_KIND_SLIDES:
                return R.drawable.chat_ic_ft_slides;
            case FT_KIND_ARCHIVE:
                return R.drawable.chat_ic_ft_archive;
            case FT_KIND_APK:
                return R.drawable.chat_ic_ft_apk;
            case FT_KIND_CODE:
                return R.drawable.chat_ic_ft_code;
            default:
                return R.drawable.chat_ic_ft_file;
        }
    }

    /** Solid tile color for the file type. */
    static int ftTypeColor(String mime, String filename)
    {
        switch (ftKind(mime, filename))
        {
            case FT_KIND_VIDEO:
                return FT_COLOR_VIDEO;
            case FT_KIND_IMAGE:
                return FT_COLOR_IMAGE;
            case FT_KIND_AUDIO:
                return FT_COLOR_AUDIO;
            case FT_KIND_PDF:
                return FT_COLOR_PDF;
            case FT_KIND_DOC:
            case FT_KIND_SHEET:
            case FT_KIND_SLIDES:
                return FT_COLOR_DOC;
            case FT_KIND_ARCHIVE:
                return FT_COLOR_ARCHIVE;
            default:
                return FT_COLOR_OTHER;
        }
    }

    /**
     * String resource with the name of the color group of a file, for the
     * legend of the summary card in the chat tabs. Same groups as
     * ftTypeColor(): one name per color. (Not ftTypeLabel(): that one
     * returns the short type text like "PDF" or "Image" for the file rows.)
     */
    static int ftKindNameRes(String mime, String filename)
    {
        switch (ftKind(mime, filename))
        {
            case FT_KIND_VIDEO:
                return R.string.chat_ft_kind_video;
            case FT_KIND_IMAGE:
                return R.string.chat_ft_kind_image;
            case FT_KIND_AUDIO:
                return R.string.chat_ft_kind_audio;
            case FT_KIND_PDF:
                return R.string.chat_ft_kind_pdf;
            case FT_KIND_DOC:
            case FT_KIND_SHEET:
            case FT_KIND_SLIDES:
                return R.string.chat_ft_kind_doc;
            case FT_KIND_ARCHIVE:
                return R.string.chat_ft_kind_archive;
            default:
                return R.string.chat_ft_kind_other;
        }
    }

    /**
     * Shows the file type on a tile: a white Material icon on a solid tile
     * in the color of the file kind. The tile is the parent view of the icon.
     */
    static void ftBindIcon(ImageView icon_view, String mime, String filename)
    {
        try
        {
            icon_view.setImageResource(ftTypeIcon(mime, filename));
            icon_view.setImageTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
            final View tile = (View) icon_view.getParent();
            final GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.RECTANGLE);
            shape.setCornerRadius(dp(icon_view.getContext(), FT_TILE_RADIUS_DP));
            shape.setColor(ftTypeColor(mime, filename));
            tile.setBackground(shape);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static String time(Context c, long millis)
    {
        if (millis <= 0)
        {
            return "";
        }
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(millis));










    }

    /** Local calendar day, not a fixed 24-hour interval. */
    static String date(Context c, long millis)
    {
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(millis);
        Calendar today = Calendar.getInstance();
        if (sameDay(day, today))
        {
            return c.getString(R.string.chat_today);
        }
        today.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(day, today))
        {
            return c.getString(R.string.chat_yesterday);
        }
        int flags = DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_YEAR | DateUtils.FORMAT_ABBREV_MONTH;
        return DateUtils.formatDateTime(c, millis, flags);
    }

    static boolean sameDay(Calendar a, Calendar b)
    {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    static void select(View container, boolean selected)
    {
        if (container == null)
        {
            return;
        }
        // Click-time path: the container is attached, so the item root can be
        // found by climbing parents.
        select(messageRow(container), container, selected);
    }

    /**
     * Bind-time path: the adapter already knows the RecyclerView item root
     * (holder.itemView), so pass it in directly instead of climbing parents.
     *
     * During onBindViewHolder after notifyDataSetChanged() the holder is
     * typically a detached recycled view (parent == null), so messageRow()
     * cannot find the RecyclerView and would fall back to the container.
     * The row itself would then keep its previous background:
     * - a recycled row that was selected stays tinted and shows the highlight
     *   on a DIFFERENT message for a moment (e.g. when the action mode finishes
     *   and redraws the list right before opening the fullscreen reader), and
     * - the tint is never cleared when the selection is dropped, so a message
     *   stays highlighted after returning from the fullscreen reader even
     *   though nothing is selected anymore.
     * Painting the known row directly fixes both, independent of attach state.
     */
    static void select(View row, View container, boolean selected)
    {
        // Clear any legacy selection tint on the clicked/bound container itself.
        if (container != null)
        {
            container.setBackgroundColor(Color.TRANSPARENT);
        }
        if (row == null)
        {
            return;
        }
        row.setBackgroundColor(selected ? color(row, R.color.chat_selection) : Color.TRANSPARENT);
    }

    /**
     * Find the RecyclerView item root for any descendant view. Message layouts
     * have different nesting depths (text rows use a swipe surface, file rows
     * do not), so a fixed number of getParent() calls can land on the
     * RecyclerView itself and tint the whole list.
     */
    static View messageRow(View view)
    {
        if (view == null)
        {
            return null;
        }
        View current = view;
        while (current.getParent() instanceof View)
        {
            if (current.getParent() instanceof RecyclerView)
            {
                return current;
            }
            current = (View) current.getParent();
        }
        // Fallback for callers outside a RecyclerView: never climb into the
        // activity/window root; keep the change scoped to the supplied view.
        return view;
    }

    /** Check permission and temp folder before starting an audio recording. */
    static boolean prepareAudioRecording(final Activity a)
    {
        if (a == null)
        {
            return false;
        }
        if (ContextCompat.checkSelfPermission(a, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
        {
            ActivityCompat.requestPermissions(a, new String[]{Manifest.permission.RECORD_AUDIO}, REQ_RECORD_AUDIO);
            audioToast(a, a.getString(R.string.chat_audio_permission_needed));
            return false;
        }
        try
        {
            final java.io.File dir = new java.io.File(MainActivity.SD_CARD_TMP_DIR);
            if (!dir.exists() && !dir.mkdirs())
            {
                audioToast(a, a.getString(R.string.chat_audio_temp_dir_failed));
                return false;
            }
        }
        catch (Exception e)
        {
            audioToast(a, a.getString(R.string.chat_audio_temp_dir_failed));
            return false;
        }
        return true;
    }

    static void audioToast(final Activity a, final String msg)
    {
        if (a == null || msg == null)
        {
            return;
        }
        a.runOnUiThread(() -> HelperGeneric.display_toast_with_context(a, msg, true, 0));
    }

    /**
     * Update the audio-record button from a worker thread. All view mutation is
     * posted to the UI thread; the worker thread only handles recording/file IO.
     */
    static void recordButtonState(final View button, final int icon, final boolean recording)
    {
        if (button == null)
        {
            return;
        }
        final Runnable update = () ->
        {
            try
            {
                if (button instanceof ImageButton)
                {
                    ((ImageButton) button).setImageResource(icon);
                }
                if (recording)
                {
                    button.setBackgroundColor(Color.parseColor("#FF0000"));
                    if (button instanceof ImageButton)
                    {
                        ((ImageButton) button).setColorFilter(Color.WHITE);
                    }
                }
                else
                {
                    // Restore the normal composer action-button style. Using select()
                    // here would leave the mic button transparent after recording.
                    button.setBackgroundResource(R.drawable.chat_send_bg);
                    if (button instanceof ImageButton)
                    {
                        ((ImageButton) button).setColorFilter(Color.WHITE);
                    }
                }
            }
            catch (Exception ignored)
            {
            }
        };
        final Context c = button.getContext();
        if (c instanceof Activity)
        {
            ((Activity) c).runOnUiThread(update);
        }
        else
        {
            button.post(update);
        }
    }

    /** Called AFTER legacy binding, so recycled rows never retain old colors or alignment. */
    static long messageTimestamp(Message m)
    {
        return m.direction != 0 || m.msg_version == 1 ? m.sent_timestamp : m.rcvd_timestamp;
    }

    static long messageTimestamp(com.zoffcc.applications.sorm.ConferenceMessage m)
    {
        return m.sent_timestamp;
    }

    static long messageTimestamp(com.zoffcc.applications.sorm.GroupMessage m)
    {
        return m.sent_timestamp;
    }

    private static final String EDITED_AND_TIME_SPACE = "  ";

    /** Text size of the "N selected" title in select mode, in sp. */
    private static final int SELECT_TITLE_SP = 18;

    /** Alpha of the composer while messages are selected. */
    private static final float SELECT_COMPOSER_ALPHA = 0.5f;

    /**
     * Gives the select action bar the chat header look: header color, as
     * high as the header, Material close icon and a bold white title.
     * The action bar views belong to AppCompat, so they are found by name.
     */
    static void styleActionMode(final Activity a)
    {
        a.getWindow().getDecorView().post(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    final View bar = a.findViewById(a.getResources().getIdentifier("action_mode_bar", "id",
                                                                                   a.getPackageName()));
                    if (bar == null)
                    {
                        return;
                    }
                    bar.setBackgroundResource(R.drawable.chat_header_bg);
                    final View toolbar = a.findViewById(R.id.toolbar);
                    if ((toolbar != null) && (toolbar.getHeight() > 0))
                    {
                        try
                        {
                            bar.getClass().getMethod("setContentHeight", int.class).invoke(bar, toolbar.getHeight());
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }
                    }
                    final View close = bar.findViewById(a.getResources().getIdentifier("action_mode_close_button",
                                                                                       "id", a.getPackageName()));
                    if (close instanceof ImageView)
                    {
                        ((ImageView) close).setImageResource(R.drawable.chat_ic_close);
                        ((ImageView) close).setImageTintList(
                                android.content.res.ColorStateList.valueOf(color(a, R.color.chat_on_header)));
                    }
                    final View title = bar.findViewById(a.getResources().getIdentifier("action_bar_title", "id",
                                                                                       a.getPackageName()));
                    if (title instanceof TextView)
                    {
                        ((TextView) title).setTextColor(color(a, R.color.chat_on_header));
                        ((TextView) title).setTypeface(Typeface.DEFAULT_BOLD);
                        ((TextView) title).setTextSize(TypedValue.COMPLEX_UNIT_SP, SELECT_TITLE_SP);
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    /** Dims the composer while messages are selected. */
    static void dimComposer(Activity a, boolean dimmed)
    {
        try
        {
            final View composer = a.findViewById(R.id.emoji_bar);
            if (composer != null)
            {
                composer.setAlpha(dimmed ? SELECT_COMPOSER_ALPHA : 1f);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Extra space above the first bubble of a group, on top of the 4dp gap. */
    private static final int GROUP_GAP_EXTRA_DP = 6;

    /**
     * Bubbles of the same sender sit 4dp apart. When the sender changes,
     * the new group gets some extra space above it (10dp in total).
     */
    static void bindGroupGap(View row, boolean outgoing, boolean has_previous, boolean previous_outgoing)
    {
        bindSenderGap(row, has_previous && (outgoing != previous_outgoing));
    }

    /**
     * Group chat version: a new sender (other person or other direction)
     * gets the extra space above, messages of the same sender stay close.
     */
    static void bindSenderGap(View row, boolean new_sender)
    {
        try
        {
            final int extra = new_sender ? dp(row.getContext(), GROUP_GAP_EXTRA_DP) : 0;
            row.setPadding(row.getPaddingLeft(), extra, row.getPaddingRight(), row.getPaddingBottom());
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static void bindDate(View row, String current, String previous, long timestamp, boolean outgoing)
    {
        View header = row.findViewById(R.id.message_text_date);
        TextView label = row.findViewById(R.id.message_text_date_string);
        if (header == null || label == null)
        {
            return;
        }
        boolean show = timestamp > 0 && current != null && !current.isEmpty() && !current.equals(previous);
        header.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show)
        {
            label.setText(current);
        }
    }

    static void decorate(View row, int type, long timestamp, boolean outgoing, boolean read,
                         boolean relay, boolean push, boolean selected, boolean multiUser, boolean synced, int confirmations,
                         String peerPubkey)
    {
        final Context c = row.getContext();
        final boolean text = type == Message_model.TEXT_INCOMING_NOT_READ || type == Message_model.TEXT_OUTGOING_NOT_READ || type == Message_model.TEXT_OUTGOING_HAVE_READ;
        final boolean system = type == Message_model.PAGING_OLDER || type == Message_model.PAGING_NEWER;
        final View container = row.findViewById(R.id.layout_message_container);
        if (container == null)
        {
            return;
        }
        // "row" is holder.itemView: the actual RecyclerView item root. Use it
        // directly so the selection tint is always painted/cleared on the right
        // view, even while the holder is detached during a rebind.
        select(row, container, selected);
        final TextView body = row.findViewById(R.id.m_text);
        if (system)
        {
            View header = row.findViewById(R.id.message_text_date);
            if (header != null)
            {
                header.setVisibility(View.GONE);
            }
            // the "load all messages" card gets its look from its layout
            // (message_list_paging_older.xml), nothing is restyled here
            return;
        }
        // Export and share live in the select action bar and the message
        // sheet now. Finished files no longer show buttons inside the bubble.
        final View exportBar = row.findViewById(R.id.ft_export_button_container);
        if (exportBar != null)
        {
            exportBar.setVisibility(View.GONE);
        }
        final TextView date = row.findViewById(R.id.date_time);
        final ImageView icon = row.findViewById(R.id.m_icon);
        style_bubble_shape(row, outgoing, multiUser, peerPubkey, c, text, container);
        style_sender_and_text(row, timestamp, multiUser, peerPubkey, c, text, body, date);
        show_receipt_icons(timestamp, outgoing, read, relay, push, multiUser, synced, confirmations, c, text, date, icon);
        final View header = row.findViewById(R.id.message_text_date);
        if (header != null)
        {
            for (int i = 0; i < ((ViewGroup) header).getChildCount(); i++)
            {
                View child = ((ViewGroup) header).getChildAt(i);
                if (!(child instanceof ImageView))
                {
                    continue;
                }
                child.setVisibility(View.GONE);

            }
            if (header instanceof LinearLayout)
            {
                ((LinearLayout) header).setGravity(android.view.Gravity.CENTER);
            }
            TextView label = row.findViewById(R.id.message_text_date_string);
            if (label != null)
            {
                label.setBackgroundResource(R.drawable.chat_date_bg);
                label.setTextColor(metadataColor(c));
                label.setPadding(dp(c, LABEL_PAD_H_DP), dp(c, LABEL_PAD_V_DP), dp(c, LABEL_PAD_H_DP), dp(c, LABEL_PAD_V_DP));
            }
        }
    }

    /** Part of decorate(): sets the bubble color, stripe and padding. */
    private static void style_bubble_shape(final View row, final boolean outgoing, final boolean multiUser, final String peerPubkey, final Context c, final boolean text, final View container)
    {
        try
        {
            final View avatar = row.findViewById(R.id.img_avatar);
            final View corner = row.findViewById(R.id.img_corner);
            if (avatar != null)
            {
                avatar.setVisibility(View.GONE);
            }
            if (corner != null)
            {
                corner.setVisibility(View.GONE);
            }
            final View bubble = row.findViewById(outgoing ? R.id.ft_outgoing_rounded_bg : R.id.ft_incoming_rounded_bg) != null
                    ? row.findViewById(outgoing ? R.id.ft_outgoing_rounded_bg : R.id.ft_incoming_rounded_bg)
                    : row.findViewById(R.id.text_block_group) != null ? row.findViewById(R.id.text_block_group) : row.findViewById(R.id.m_container);
            if (bubble != null)
            {
                if (multiUser && (!outgoing) && (peerPubkey != null) && (!"-1".equals(peerPubkey)))
                {
                    // group chat: incoming bubble with a stripe in the sender's color
                    final int fill = ChatGroupStyle.incoming_color(c);
                    bubble.setBackground(ChatGroupStyle.bubble(c, false, fill,
                                                               ChatGroupStyle.stripe_color(c, senderColor(c, peerPubkey), fill)));
                }
                else
                {
                    bubble.setBackgroundResource(outgoing ? R.drawable.chat_bubble_outgoing : R.drawable.chat_bubble_incoming);
                }
                bubble.setPadding(dp(c, BUBBLE_PAD_H_DP), dp(c, BUBBLE_PAD_TOP_DP), dp(c, BUBBLE_PAD_H_DP), dp(c, BUBBLE_PAD_BOTTOM_DP));
                bubble.setMinimumHeight(0);
                if (bubble.getLayoutParams() instanceof LinearLayout.LayoutParams)
                {
                    LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) bubble.getLayoutParams();
                    p.weight = 0;
                    p.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                    // Text rows already have 8dp horizontal surface padding. File
                    // rows do not, so keep file bubbles off the aligned screen edge.
                    // Keep this value in dp and convert it only once below.
                    final int edgeDp = !text ? 8 : 0;
                    p.setMargins(dp(c, outgoing ? BUBBLE_FAR_MARGIN_DP : edgeDp), 0, dp(c, outgoing ? edgeDp : BUBBLE_FAR_MARGIN_DP), 0);
                    bubble.setLayoutParams(p);
                }
            }
            if (container instanceof LinearLayout)
            {
                ((LinearLayout) container).setGravity(outgoing ? android.view.Gravity.END : android.view.Gravity.START);
                ((LinearLayout) container).setOrientation(LinearLayout.HORIZONTAL);
            }
            if (!text)
            {
                // Text rows get 2dp above/below from msg_swipe_surface. File rows
                // lack that surface, so give every file row the same gap instead
                // of letting incoming files sit flush against the previous row.
                final int vertical = dp(c, 2);
                container.setPadding(container.getPaddingLeft(), vertical, container.getPaddingRight(), vertical);

                // keep the whole file card on the screen (small screens)
                fit_file_card_width(c, row);
            }
            // File rows retain their original nested controls; their outer row supplies alignment.
            final View alignment = row.findViewById(R.id.layout2) != null ? row.findViewById(R.id.layout2) : row.findViewById(R.id.layout1);
            if (alignment instanceof LinearLayout)
            {
                ((LinearLayout) alignment).setGravity(outgoing ? android.view.Gravity.END : android.view.Gravity.START);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of decorate(): styles the sender label and the message text. */
    private static void style_sender_and_text(final View row, final long timestamp, final boolean multiUser, final String peerPubkey, final Context c, final boolean text, final TextView body, final TextView date)
    {
        try
        {
            if (body != null)
            {
                body.setTextColor(textColor(c));
                final int link = linkColor(c);
                body.setLinkTextColor(link);
                // The autolink view bakes link colors into spans, so setLinkTextColor
                // alone is not enough. Rebuild the spans with the accessible color.
                if (body instanceof com.luseen.autolinklibrary.EmojiTextViewLinks)
                {
                    ((com.luseen.autolinklibrary.EmojiTextViewLinks) body).recolorLinks(
                            link, ColorUtils.setAlphaComponent(link, 0x40));
                }
                body.setMaxWidth(Math.max(dp(c, BODY_MIN_W_DP), c.getResources().getDisplayMetrics().widthPixels - dp(c, BODY_SIDE_SPACE_DP)));
            }
            if (date != null)
            {
                date.setVisibility(View.VISIBLE);
                date.setText(time(c, timestamp));
                date.setTextColor(metadataColor(c));
                date.setTextSize(TypedValue.COMPLEX_UNIT_SP, DATE_TEXT_SP);
                date.setMaxLines(1);
                if (!text)
                {
                    date.setGravity(android.view.Gravity.END);
                }
            }
            final TextView peer = row.findViewById(R.id.peer_name_text);
            if (peer != null && peer.getVisibility() == View.VISIBLE)
            {
                peer.setTextColor(senderColor(c, peerPubkey));
                // Clean medium-weight sender label, slightly larger than metadata.
                Typeface peerTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL);
                if (peerTypeface == Typeface.DEFAULT)
                {
                    peerTypeface = Typeface.DEFAULT_BOLD;
                }
                peer.setTypeface(peerTypeface);
                peer.setTextSize(TypedValue.COMPLEX_UNIT_SP, NAME_TEXT_SP);
                if (multiUser)
                {
                    // group chat: plain "Name <middle dot> abc123" line, no chip
                    peer.setBackground(null);
                    peer.setPadding(0, 0, 0, dp(c, 2));
                    ChatGroupStyle.style_peer_label(peer, peerPubkey, senderColor(c, peerPubkey), metadataColor(c));
                }
                else if (!night(c))
                {
                    GradientDrawable chip = new GradientDrawable();
                    chip.setShape(GradientDrawable.RECTANGLE);
                    chip.setCornerRadius(dp(c, CHIP_RADIUS_DP));
                    chip.setColor(color(c, R.color.chat_peer_chip));
                    peer.setBackground(chip);
                    peer.setPadding(dp(c, PEER_PAD_H_DP), dp(c, 1), dp(c, PEER_PAD_H_DP), dp(c, 2));
                }
                else
                {
                    peer.setBackground(null);
                    peer.setPadding(0, 0, 0, dp(c, 2));
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of decorate(): shows the sent and read check marks. */
    private static void show_receipt_icons(final long timestamp, final boolean outgoing, final boolean read, final boolean relay, final boolean push, final boolean multiUser, final boolean synced, final int confirmations, final Context c, final boolean text, final TextView date, final ImageView icon)
    {
        try
        {
            if (icon != null)
            {
                if (!text)
                {
                    // File transfers show progress and actions, not message
                    // receipts. Hide sent/read checkmarks on file bubbles.
                    icon.setVisibility(View.GONE);
                    icon.setContentDescription(null);
                }
                else if ((!outgoing) && multiUser && (date != null))
                {
                    // group chat: a dot before the time says how the message came:
                    // teal = directly, amber = synced through other peers (with count)
                    icon.setVisibility(View.GONE);
                    date.setText(ChatGroupStyle.delivery_time(c, time(c, timestamp), synced, confirmations));
                    date.setContentDescription(synced ? c.getString(R.string.chat_sync_confirmations, confirmations)
                                                      : null);
                }
                else if (!outgoing)
                {
                    // Do not replace NGC sync confirmation badges with fake delivery receipts.
                    icon.setVisibility(synced ? View.VISIBLE : View.GONE);
                    if (synced)
                    {
                        icon.setContentDescription(c.getString(R.string.chat_sync_confirmations, confirmations));
                    }
                }
                else
                {
                    icon.setVisibility(View.VISIBLE);
                    icon.clearColorFilter();
                    int label;
                    if (multiUser)
                    {
                        decorate_repeatedBlock1(c, icon);
                        label = R.string.chat_sent;
                    }
                    else if (read)
                    {
                        icon.setImageResource(R.drawable.chat_ic_checks);
                        icon.setColorFilter(readColor(c));
                        label = R.string.chat_read;
                    }
                    else if (relay || push)
                    {
                        decorate_repeatedBlock1(c, icon);
                        label = relay ? R.string.chat_relayed : R.string.chat_push_requested;
                    }
                    else
                    {
                        icon.setImageResource(R.drawable.chat_ic_pending);
                        icon.setColorFilter(metadataColor(c));
                        label = R.string.chat_pending;
                    }
                    icon.setContentDescription(c.getString(label));
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Friend chat: puts the word "edited" before the time. As long as the friend does not have an
     * own edit, the message looks like a message that was not delivered yet.
     * HINT: call this after decorate()
     */
    static void show_edited_mark(final View row, final int mark)
    {
        try
        {
            final TextView date = row.findViewById(R.id.date_time);
            final ImageView icon = row.findViewById(R.id.m_icon);
            if ((mark == MessageEditMarks.NOT_EDITED) || (date == null) || (icon == null))
            {
                return;
            }

            final Context c = row.getContext();
            date.setText(c.getString(R.string.chat_edited) + EDITED_AND_TIME_SPACE + date.getText());
            if (mark == MessageEditMarks.EDIT_AT_RELAY)
            {
                decorate_repeatedBlock1(c, icon);
                icon.setContentDescription(c.getString(R.string.chat_relayed));
            }
            else if (mark == MessageEditMarks.EDIT_NOT_DELIVERED)
            {
                icon.setImageResource(R.drawable.chat_ic_pending);
                icon.setColorFilter(metadataColor(c));
                icon.setContentDescription(c.getString(R.string.chat_pending));
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- extracted repeated block (was duplicated 2 times in decorate) ----
    private static void decorate_repeatedBlock1(Context c, ImageView icon)
    {
        icon.setImageResource(R.drawable.chat_ic_check);
        icon.setColorFilter(metadataColor(c));
    }

    /**
     * Vivid, clearly-distinct sender-name colors for the redesigned bubbles.
     *
     * The previous approach generated a hue and then blended it toward black or
     * white until it hit a high contrast ratio. That desaturated every peer into
     * a near-identical muddy tone, so the colors were hard to tell apart.
     *
     * In light mode the sender label is drawn on a soft grey rounded chip, so
     * the palette is tuned for that chip instead of bare white. The colors keep
     * at least 4.5:1 contrast on the chip and remain perceptually separated.
     * The dark palette is unchanged.
     */
    private static final int[] SENDER_LIGHT = {
                        0xFFE60000, // 1. Pure Bright Red (4.63:1)
                        0xFFCC4B00, // 2. Vivid Burnt Orange (4.76:1)
                        0xFF198700, // 3. Pure Bright Green (4.69:1)
                        0xFF008080, // 4. True Teal (4.75:1)
                        0xFF0055FF, // 5. Electric Cobalt Blue (5.87:1)
                        0xFF7B00E6, // 6. Bright Electric Violet (6.52:1)
                        0xFFC7007D, // 7. Deep Fuchsia Magenta (5.58:1)
                        0xFF5D4037  // 8. Rich Dark Chocolate (9.32:1)
    };
    private static final int[] SENDER_DARK = {
            0xFFFF8282, 0xFFFF8754, 0xFFFFD70D, 0xFFD7FF0D, 0xFF72FF0D, 0xFF0DFFAE,
            0xFF0DFFFF, 0xFF17B2FF, 0xFFA49CFF, 0xFFC891FF, 0xFFFF78DD, 0xFFFF82AC
    };

    /**
     * Stable sender color keyed by the peer public key (never the display name),
     * so a peer keeps the same color when their name changes.
     */
    /** Sender color from the light palette, also in dark mode (for text on the bright private cards). */
    static int senderColor(Context c, String peerPubkey, boolean light_palette)
    {
        if (!light_palette)
        {
            return senderColor(c, peerPubkey);
        }
        final String key = peerPubkey == null ? "" : peerPubkey.trim().toLowerCase(Locale.ROOT);
        return SENDER_LIGHT[Math.floorMod(key.hashCode(), SENDER_LIGHT.length)];
    }

    static int senderColor(Context c, String peerPubkey)
    {
        final String key = peerPubkey == null ? "" : peerPubkey.trim().toLowerCase(Locale.ROOT);
        final int hash = key.hashCode();
        final int[] palette = night(c) ? SENDER_DARK : SENDER_LIGHT;
        return palette[Math.floorMod(hash, palette.length)];
    }

    abstract static class SimpleWatcher implements TextWatcher
    {
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after)
        {
        }
        @Override public void onTextChanged(CharSequence s, int start, int before, int count)
        {
        }
    }

    /**
     * Keeps the name in the chat header readable with large system fonts:
     * the bigger the font scale, the smaller the text size in sp.
     */
    static void fit_header_text_size(final Context c, final TextView header_name)
    {
        try
        {
            if ((c == null) || (header_name == null))
            {
                return;
            }
            final float font_scale = c.getResources().getConfiguration().fontScale;
            if (font_scale > 1.0f)
            {
                header_name.setTextSize(TypedValue.COMPLEX_UNIT_SP, HEADER_TEXT_SIZE_SP / font_scale);
            }
            else
            {
                header_name.setTextSize(TypedValue.COMPLEX_UNIT_SP, HEADER_TEXT_SIZE_SP);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Shows a message row as selected (gray) or not selected (no background).
     *
     * @param selected_ids the ids of all selected messages of the open chat
     * @return true if this message is selected
     */
    static boolean bind_selection_highlight(final View row, final java.util.List<Long> selected_ids, final long message_id)
    {
        boolean selected = false;
        try
        {
            if ((selected_ids != null) && (!selected_ids.isEmpty()))
            {
                selected = selected_ids.contains(message_id);
            }
            row.setBackgroundColor(selected ? Color.GRAY : Color.TRANSPARENT);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return selected;
    }

    /**
     * Sets up the picture or file tile of a group file bubble:
     * a tap opens the file; while messages are being selected a tap selects
     * this message instead (like a tap on the bubble); a long press starts
     * selecting.
     */
    static void bind_group_file_tile(final View tile, final View bubble,
                                     final com.zoffcc.applications.sorm.GroupMessage message,
                                     final View.OnClickListener select_listener,
                                     final View.OnLongClickListener long_click_listener)
    {
        try
        {
            tile.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    try
                    {
                        if (!MainActivity.selected_group_messages.isEmpty())
                        {
                            select_listener.onClick(bubble);
                        }
                        else
                        {
                            HelperFiletransfer.open_file_message(v.getContext(), ChatTabPanel.message_from_group(message));
                        }
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
            });
            tile.setOnLongClickListener(long_click_listener);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Number of rows of a message list. A list that is not set yet counts as empty.
     * Shared by the friend, group and conference message adapters.
     */
    static int size_of(final java.util.List<?> items)
    {
        if (items == null)
        {
            return 0;
        }
        return items.size();
    }

    /**
     * Reads one row of a message list with a bounds check.
     *
     * @return the item, or null when the position is outside the list
     */
    static <T> T item_at(final java.util.List<T> items, final int position)
    {
        try
        {
            if ((items != null) && (position >= 0) && (position < items.size()))
            {
                return items.get(position);
            }
        }
        catch (Exception e)
        {
            // the list changed while it was read: treated as "no item"
            e.printStackTrace();
        }
        return null;
    }

    /**
     * Tells if a message text consists of emojis only. The answer for a row is
     * remembered in the given cache, because the check is slow.
     */
    static boolean is_only_emojis_cached(final android.util.SparseArray<Boolean> cache, final int position, final String text)
    {
        final int idx = cache.indexOfKey(position);
        if (idx >= 0)
        {
            final Boolean cached = cache.valueAt(idx);
            if (cached != null)
            {
                return cached;
            }
        }
        final boolean result = com.vanniktech.emoji.EmojiUtils.isOnlyEmojis(text);
        cache.put(position, result);
        return result;
    }

    /**
     * True for the key press that sends the typed message: Enter (also on the
     * number pad) going down without Shift. Shift + Enter makes a new line.
     */
    static boolean is_send_key_event(final android.view.KeyEvent event)
    {
        try
        {
            if (event.getAction() != android.view.KeyEvent.ACTION_DOWN)
            {
                return false;
            }

            final int key_code = event.getKeyCode();
            if ((key_code != android.view.KeyEvent.KEYCODE_ENTER) &&
                (key_code != android.view.KeyEvent.KEYCODE_NUMPAD_ENTER))
            {
                return false;
            }

            return !event.isShiftPressed();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return false;
    }

    /** Gives the time of the message that is shown in one row of a message list. */
    interface RowTimestamps
    {
        long timestamp_at(int position);
    }

    /** How many neighbour rows are checked to find a row that has a time. */
    private static final int SCROLL_DATE_SEARCH_ROWS = 4;

    /**
     * Text for the floating date header while a chat is scrolled.
     * <p>
     * Rows like "load all messages" are no real messages and have no time
     * (0, which would show as 1 Jan 1970). For such a row the date of the
     * next real message below is used, or else of the one above.
     *
     * @return the date text, or an empty text when no row with a time is near
     */
    static String scroll_date_text(final Context c, final RowTimestamps rows, final int row_count, final int position)
    {
        try
        {
            if ((rows == null) || (position < 0) || (position >= row_count))
            {
                return "";
            }

            // this row first, then the rows below it
            for (int i = position; (i < row_count) && (i <= position + SCROLL_DATE_SEARCH_ROWS); i++)
            {
                final long timestamp = rows.timestamp_at(i);
                if (timestamp > 0)
                {
                    return date(c, timestamp);
                }
            }

            // nothing below: try the rows above
            for (int i = position - 1; (i >= 0) && (i >= position - SCROLL_DATE_SEARCH_ROWS); i--)
            {
                final long timestamp = rows.timestamp_at(i);
                if (timestamp > 0)
                {
                    return date(c, timestamp);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return "";
    }

    /**
     * The emoji picker of the chats, in the colors of the message input bar.
     * The library's own defaults ignore the night mode (always white,
     * with the pink theme accent on the selected tab), so all colors are set here.
     */
    static EmojiPopup.Builder emojiPickerBuilder(final View rootView)
    {
        final EmojiPopup.Builder builder = EmojiPopup.Builder.fromRootView(rootView);
        try
        {
            final Context c = rootView.getContext();
            builder.setRecentEmoji(LastUsedEmojis.get(c));
            builder.setPageTransformer(new LastUsedEmojisBar());
            builder.setBackgroundColor(ContextCompat.getColor(c, R.color.chat_composer));
            builder.setIconColor(ContextCompat.getColor(c, R.color.chat_metadata));
            builder.setSelectedIconColor(ContextCompat.getColor(c, R.color.chat_accent));
            builder.setDividerColor(ContextCompat.getColor(c, R.color.chat_emoji_divider));
        }
        catch (Exception e)
        {
            // the picker still works, just in the library's default colors
            e.printStackTrace();
        }
        return builder;
    }
}
